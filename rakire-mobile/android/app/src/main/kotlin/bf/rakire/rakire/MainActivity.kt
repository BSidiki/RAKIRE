package bf.rakire.rakire

import bf.rakire.rakire.diffusion.Diffusion
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine

class MainActivity : FlutterActivity() {
    private var diffusion: Diffusion? = null

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        diffusion = Diffusion.enregistrer(flutterEngine, this)
    }

    // La demande de caméra et de micro des directs est faite par Diffusion : sa réponse
    // arrive ici, et lui est relayée.
    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray,
    ) {
        if (diffusion?.auResultatDesPermissions(requestCode, grantResults) != true) {
            super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        }
    }

    override fun onDestroy() {
        diffusion?.let { it.fermer() }
        super.onDestroy()
    }
}
