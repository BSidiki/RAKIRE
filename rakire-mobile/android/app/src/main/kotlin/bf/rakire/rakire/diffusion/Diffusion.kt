package bf.rakire.rakire.diffusion

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.SurfaceTexture
import android.os.Handler
import android.os.Looper
import android.view.TextureView
import android.view.View
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.pedro.common.ConnectChecker
import com.pedro.common.StreamingStatsReport
import com.pedro.encoder.input.sources.video.Camera2Source
import com.pedro.encoder.input.video.CameraHelper
import com.pedro.library.generic.GenericStream
import com.pedro.library.util.QueueAwareBitrateAdapter
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.EventChannel
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import io.flutter.plugin.common.StandardMessageCodec
import io.flutter.plugin.platform.PlatformView
import io.flutter.plugin.platform.PlatformViewFactory

/**
 * Diffusion d'un direct depuis la caméra, en RTMP, par RootEncoder (Apache 2.0).
 *
 * Remplace le module apivideo_live_stream : ses bibliothèques natives, alignées sur 4 Ko,
 * seraient refusées par Google Play, et il échouait au démarrage sur certains appareils.
 * RootEncoder est écrit en Kotlin pur — rien à aligner — et maintenu activement.
 *
 * Trois canaux :
 * - `bf.rakire/diffusion` : preparer, demarrer, arreter, changerDeCamera, liberer ;
 * - `bf.rakire/diffusion/evenements` : connecte, reconnexion, echec, deconnecte, debit ;
 * - la vue `bf.rakire/apercu` : l'aperçu de la caméra, une TextureView.
 */
class Diffusion(private val activity: Activity) : ConnectChecker {

    companion object {
        const val CANAL = "bf.rakire/diffusion"
        const val EVENEMENTS = "bf.rakire/diffusion/evenements"
        const val APERCU = "bf.rakire/apercu"
        private const val CODE_PERMISSIONS = 4812

        /** Tentatives de reconnexion après une coupure, et leur intervalle. */
        private const val TENTATIVES = 12
        private const val INTERVALLE_MS = 4000L

        fun enregistrer(engine: FlutterEngine, activity: Activity): Diffusion {
            val diffusion = Diffusion(activity)
            val messager = engine.dartExecutor.binaryMessenger
            MethodChannel(messager, CANAL).setMethodCallHandler(diffusion::recevoir)
            EventChannel(messager, EVENEMENTS).setStreamHandler(object : EventChannel.StreamHandler {
                override fun onListen(arguments: Any?, sink: EventChannel.EventSink) {
                    diffusion.evenements = sink
                }

                override fun onCancel(arguments: Any?) {
                    diffusion.evenements = null
                }
            })
            engine.platformViewsController.registry.registerViewFactory(APERCU, diffusion.FabriqueDApercu())
            return diffusion
        }
    }

    private val principal = Handler(Looper.getMainLooper())
    private var flux: GenericStream? = null
    private var adaptateur: QueueAwareBitrateAdapter? = null
    private var debitAudio = 64_000
    private var apercu: TextureView? = null
    private var enAttenteDePermission: MethodChannel.Result? = null
    private var reglagesEnAttente: MethodCall? = null
    var evenements: EventChannel.EventSink? = null

    // ------------------------------------------------------------------ commandes

    private fun recevoir(appel: MethodCall, resultat: MethodChannel.Result) {
        try {
            when (appel.method) {
                "preparer" -> preparer(appel, resultat)
                "demarrer" -> {
                    val url = appel.argument<String>("url")!!
                    val f = flux ?: return resultat.error("NON_PREPARE", "Diffusion non préparée", null)
                    adaptateur?.reset()
                    f.startStream(url)
                    resultat.success(null)
                }
                "arreter" -> {
                    flux?.let { if (it.isStreaming) it.stopStream() }
                    resultat.success(null)
                }
                "changerDeCamera" -> {
                    (flux?.videoSource as? Camera2Source)?.switchCamera()
                    resultat.success(null)
                }
                "liberer" -> {
                    liberer()
                    resultat.success(null)
                }
                else -> resultat.notImplemented()
            }
        } catch (e: Exception) {
            resultat.error("DIFFUSION", e.message ?: e.javaClass.simpleName, null)
        }
    }

    private fun preparer(appel: MethodCall, resultat: MethodChannel.Result) {
        val manquantes = arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
            .filter { ContextCompat.checkSelfPermission(activity, it) != PackageManager.PERMISSION_GRANTED }
        if (manquantes.isNotEmpty()) {
            // La réponse arrive dans auResultatDesPermissions, que MainActivity relaie.
            enAttenteDePermission = resultat
            reglagesEnAttente = appel
            ActivityCompat.requestPermissions(activity, manquantes.toTypedArray(), CODE_PERMISSIONS)
            return
        }
        resultat.success(configurer(appel))
    }

    /** Relayé par MainActivity. @return vrai si la demande venait d'ici. */
    fun auResultatDesPermissions(code: Int, resultats: IntArray): Boolean {
        if (code != CODE_PERMISSIONS) return false
        val resultat = enAttenteDePermission ?: return true
        val appel = reglagesEnAttente
        enAttenteDePermission = null
        reglagesEnAttente = null
        if (resultats.isEmpty() || resultats.any { it != PackageManager.PERMISSION_GRANTED } || appel == null) {
            resultat.error("PERMISSION", "Caméra ou micro refusés", null)
        } else {
            resultat.success(configurer(appel))
        }
        return true
    }

    private fun configurer(appel: MethodCall): Boolean {
        val largeur = appel.argument<Int>("largeur") ?: 854
        val hauteur = appel.argument<Int>("hauteur") ?: 480
        val debitVideo = appel.argument<Int>("debitVideo") ?: 900_000
        debitAudio = appel.argument<Int>("debitAudio") ?: 64_000
        val images = appel.argument<Int>("images") ?: 25
        val avant = appel.argument<Boolean>("cameraAvant") ?: true

        val f = flux ?: GenericStream(activity, this).also { flux = it }
        f.getGlInterface().autoHandleOrientation = true
        f.getStreamClient().setReTries(TENTATIVES)
        if (avant) {
            val camera = f.videoSource as? Camera2Source
            if (camera != null && camera.getCameraFacing() != CameraHelper.Facing.FRONT) camera.switchCamera()
        }
        val rotation = CameraHelper.getCameraOrientation(activity)
        val video = f.prepareVideo(largeur, hauteur, debitVideo, fps = images, rotation = rotation)
        val audio = f.prepareAudio(44_100, false, debitAudio, echoCanceler = true, noiseSuppressor = true)
        // Le débit suit le réseau : il baisse quand la file d'envoi s'allonge, remonte quand
        // elle se vide — sur une connexion mobile, c'est ce qui évite l'image figée.
        adaptateur = QueueAwareBitrateAdapter(debitVideo + debitAudio) { debit ->
            flux?.setVideoBitrateOnFly((debit - debitAudio).coerceAtLeast(150_000))
        }
        apercu?.let { demarrerLApercu(it) }
        return video && audio
    }

    /** À la destruction de l'activité : rien ne doit continuer d'envoyer. */
    fun fermer() = liberer()

    private fun liberer() {
        flux?.let {
            if (it.isStreaming) it.stopStream()
            if (it.isOnPreview) it.stopPreview()
            it.release()
        }
        flux = null
        adaptateur = null
    }

    private fun demarrerLApercu(vue: TextureView) {
        val f = flux ?: return
        if (!f.isOnPreview && vue.isAvailable) f.startPreview(vue)
    }

    // ------------------------------------------------------------------ événements

    private fun envoyer(type: String, valeur: Any? = null) {
        principal.post { evenements?.success(mapOf("type" to type, "valeur" to valeur)) }
    }

    override fun onConnectionStarted(url: String) {}

    override fun onConnectionSuccess() = envoyer("connecte")

    override fun onConnectionFailed(reason: String) {
        val f = flux
        if (f != null && f.getStreamClient().reTry(INTERVALLE_MS, reason, null)) {
            envoyer("reconnexion", reason)
        } else {
            principal.post { flux?.let { if (it.isStreaming) it.stopStream() } }
            envoyer("echec", reason)
        }
    }

    override fun onDisconnect() = envoyer("deconnecte")

    override fun onAuthError() = envoyer("echec", "auth")

    override fun onAuthSuccess() {}

    override fun onNewBitrate(bitrate: Long) = envoyer("debit", bitrate)

    override fun onStreamingStats(report: StreamingStatsReport) {
        principal.post { adaptateur?.onStreamingStats(report) }
    }

    // ------------------------------------------------------------------ aperçu

    inner class FabriqueDApercu : PlatformViewFactory(StandardMessageCodec.INSTANCE) {
        override fun create(context: Context, viewId: Int, args: Any?): PlatformView = Apercu(context)
    }

    inner class Apercu(context: Context) : PlatformView, TextureView.SurfaceTextureListener {
        private val vue = TextureView(context).also {
            it.surfaceTextureListener = this
            apercu = it
        }

        override fun getView(): View = vue

        override fun dispose() {
            if (apercu === vue) apercu = null
            flux?.let { if (it.isOnPreview) it.stopPreview() }
        }

        override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
            demarrerLApercu(vue)
            flux?.getGlInterface()?.setPreviewResolution(width, height)
        }

        override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
            flux?.getGlInterface()?.setPreviewResolution(width, height)
        }

        override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
            flux?.let { if (it.isOnPreview) it.stopPreview() }
            return true
        }

        override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {}
    }
}
