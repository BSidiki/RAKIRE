package com.rakire.media;

import com.rakire.domain.enums.VideoQuality;
import com.rakire.domain.enums.VideoRejectionReason;
import com.rakire.domain.enums.VideoStatus;
import com.rakire.domain.enums.VideoVisibility;
import com.rakire.domain.video.Video;
import com.rakire.domain.video.VideoRendition;
import com.rakire.domain.video.VideoRenditionId;
import com.rakire.repository.VideoRenditionRepository;
import com.rakire.repository.VideoRepository;
import com.rakire.storage.ObjectStorage;
import com.rakire.storage.StorageProperties;
import com.rakire.service.SoundService;
import com.rakire.service.VideoStatusPublisher;
import com.rakire.transcription.TranscriptionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Transcodage des vidéos en attente.
 *
 * <p>La reprise s'appuie sur la colonne {@code videos.status} plutôt que sur une file
 * d'attente : une vidéo restée en {@code PROCESSING} après un redémarrage est simplement
 * reprise au passage suivant, sans table ni infrastructure supplémentaire.
 *
 * <p><strong>Mono-instance</strong> : deux réplicas traiteraient la même vidéo en double
 * (voir R21). Même famille de limite que les compteurs de débit, à régler avec Redis.
 */
@Component
public class VideoProcessingJob {

    private static final Logger log = LoggerFactory.getLogger(VideoProcessingJob.class);



    private final VideoRepository videos;
    private final VideoRenditionRepository renditions;
    private final ObjectStorage storage;
    private final StorageProperties storageProperties;
    private final MediaProperties mediaProperties;
    private final Transcoder transcoder;
    private final TranscriptionService transcription;
    private final SoundService sounds;
    private final VideoStatusPublisher statuts;

    public VideoProcessingJob(VideoRepository videos, VideoRenditionRepository renditions,
                              ObjectStorage storage, StorageProperties storageProperties,
                              MediaProperties mediaProperties, Transcoder transcoder,
                              TranscriptionService transcription, SoundService sounds,
                              VideoStatusPublisher statuts) {
        this.videos = videos;
        this.renditions = renditions;
        this.storage = storage;
        this.storageProperties = storageProperties;
        this.mediaProperties = mediaProperties;
        this.transcoder = transcoder;
        this.transcription = transcription;
        this.sounds = sounds;
        this.statuts = statuts;
    }

    /**
     * Une transaction par vidéo : l'échec de l'une ne doit pas annuler le travail déjà
     * accompli sur les autres.
     */
    @Transactional
    public void traiterUneVideo(UUID videoId) {
        Video video = videos.findById(videoId).orElse(null);
        if (video == null || video.getStatus() != VideoStatus.PROCESSING) {
            return;
        }
        // Publiée ou refusée, l'auteur l'apprend — mais seulement une fois la transaction
        // validée : prévenu avant, son abonnement relirait encore « en traitement ».
        apresValidation(() -> statuts.publish(videoId));

        Path travail = null;
        try {
            URI source = storage.presignGet(storageProperties.uploadsBucket(), video.getOriginalKey(),
                    storageProperties.presignTtl());

            MediaInfo info = transcoder.probe(source);
            Refus refus = motifDeRefus(info);
            if (refus != null) {
                log.warn("Vidéo {} refusée : {}", videoId, refus.detail());
                video.setStatus(VideoStatus.REJECTED);
                video.setRejectionReason(refus.raison());
                return;
            }

            travail = Files.createTempDirectory("transcodage-" + videoId);
            String bucket = bucketDe(video.getVisibility());
            String prefixe = "videos/" + videoId + "/";

            Path vignette = transcoder.thumbnail(source, travail.resolve("thumb.jpg"));
            String cleVignette = prefixe + "thumb.jpg";
            storage.put(bucket, cleVignette, Files.readAllBytes(vignette), "image/jpeg");

            List<VideoQuality> qualites = mediaProperties.qualitesPour(info.height());
            if (qualites.isEmpty()) {
                // Source plus petite que le plus bas barreau : on produit quand même la
                // qualité la plus légère plutôt que de refuser la vidéo.
                qualites = List.of(plusBasBarreau());
            }

            for (VideoQuality qualite : qualites) {
                produire(video, source, qualite, travail, bucket, prefixe);
            }

            video.setDurationMs((int) info.duration().toMillis());
            video.setThumbnailKey(cleVignette);
            extraireLeSonOriginal(video, source, travail, prefixe, info);
            video.setStatus(VideoStatus.PUBLISHED);
            video.setPublishedAt(Instant.now());
            log.info("Vidéo {} publiée en {} qualité(s)", videoId, qualites.size());

            // Inscrite à la transcription seulement maintenant : la vidéo est déjà
            // publiée, et un échec de transcription ne remettra rien en cause.
            transcription.planifier(video);

        } catch (RuntimeException | IOException e) {
            log.error("Traitement impossible pour la vidéo {} : {}", videoId, e.toString());
            video.setStatus(VideoStatus.REJECTED);
            video.setRejectionReason(VideoRejectionReason.PROCESSING_FAILED);
        } finally {
            supprimer(travail);
        }
    }

    /**
     * HLS pour les vidéos publiques, fichier unique pour les autres.
     *
     * <p>Une URL signée ne couvre qu'un objet : les segments d'une playlist HLS ne seraient
     * pas signés, et la vidéo serait illisible (R20). Les visibilités non publiques reçoivent
     * donc un MP4 progressif, au prix de l'adaptation du débit.
     */
    private void produire(Video video, URI source, VideoQuality qualite, Path travail,
                          String bucket, String prefixe) throws IOException {

        String cle;
        long taille;

        if (video.getVisibility() == VideoVisibility.PUBLIC) {
            List<Path> fichiers = transcoder.hls(source, qualite, travail);
            taille = 0;
            for (Path fichier : fichiers) {
                String nom = fichier.getFileName().toString();
                byte[] contenu = Files.readAllBytes(fichier);
                taille += contenu.length;
                storage.put(bucket, prefixe + nom, contenu,
                        nom.endsWith(".m3u8") ? "application/vnd.apple.mpegurl" : "video/mp2t");
            }
            cle = prefixe + qualite.name().toLowerCase() + ".m3u8";
        } else {
            String nom = qualite.name().toLowerCase() + ".mp4";
            Path fichier = transcoder.mp4(source, qualite, travail.resolve(nom));
            byte[] contenu = Files.readAllBytes(fichier);
            taille = contenu.length;
            cle = prefixe + nom;
            storage.put(bucket, cle, contenu, "video/mp4");
        }

        VideoRendition rendition = new VideoRendition();
        rendition.setId(new VideoRenditionId(video.getId(), qualite));
        rendition.setPlaylistKey(cle);
        rendition.setBitrateKbps(mediaProperties.ladder().get(qualite).bitrateKbps());
        rendition.setSizeBytes(taille);
        renditions.save(rendition);
    }

    /** Un refus : son motif, montré à l'auteur, et le détail, pour les journaux. */
    private record Refus(VideoRejectionReason raison, String detail) {}

    /** @return le motif du refus, ou null si la vidéo est acceptable */
    private Refus motifDeRefus(MediaInfo info) {
        if (!info.hasVideo()) {
            // Le Content-Type annoncé ne prouvait rien : c'est ici qu'on le vérifie (R18).
            return new Refus(VideoRejectionReason.NO_VIDEO_STREAM,
                    "aucun flux vidéo — le type déclaré ne correspond pas au contenu");
        }
        if (info.duration().isZero()) {
            return new Refus(VideoRejectionReason.UNREADABLE, "durée nulle");
        }
        if (info.duration().compareTo(mediaProperties.maxDuration()) > 0) {
            return new Refus(VideoRejectionReason.TOO_LONG,
                    "durée hors limites (" + info.duration() + ")");
        }
        if (info.width() <= 0 || info.height() <= 0) {
            return new Refus(VideoRejectionReason.UNREADABLE, "dimensions illisibles");
        }
        return null;
    }

    /** Exécute après la validation, ou tout de suite s'il n'y a pas de transaction. */
    private static void apresValidation(Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            action.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }

    /**
     * Extrait la bande son et en fait un son réutilisable, rattaché à la vidéo.
     *
     * <p><strong>Seulement pour une vidéo publique.</strong> Extraire le son d'une vidéo
     * privée le rendrait réutilisable, donc audible, par n'importe qui : le contenu
     * fuirait par sa bande son. Une vidéo rendue publique après coup n'aura pas de son
     * original — limite assumée, consignée en R30.
     *
     * <p>Rien n'est extrait si la vidéo reprend déjà le son de quelqu'un d'autre : ce
     * serait republier le son d'autrui sous un nouveau nom.
     *
     * <p>Un échec n'empêche pas la publication. La vidéo est l'essentiel ; un son
     * réutilisable est un bonus, et le perdre ne justifie pas de refuser la vidéo.
     */
    private void extraireLeSonOriginal(Video video, URI source, Path travail,
                                       String prefixe, MediaInfo info) {
        if (video.getVisibility() != VideoVisibility.PUBLIC || video.getSound() != null) {
            return;
        }
        try {
            Path audio = transcoder.extractSoundtrack(source, travail.resolve("son.m4a"));
            String cleAudio = prefixe + "son.m4a";
            storage.put(storageProperties.mediaBucket(), cleAudio,
                    Files.readAllBytes(audio), "audio/mp4");

            video.setSound(sounds.creerSonOriginal(video, cleAudio,
                    (int) info.duration().toMillis()));
            video.setSoundStartMs(0);
        } catch (RuntimeException | IOException e) {
            log.warn("Son original non extrait pour la vidéo {} : {}", video.getId(), e.toString());
        }
    }

    private String bucketDe(VideoVisibility visibility) {
        return visibility == VideoVisibility.PUBLIC
                ? storageProperties.mediaBucket()
                : storageProperties.privateMediaBucket();
    }

    private VideoQuality plusBasBarreau() {
        return mediaProperties.ladder().entrySet().stream()
                .min(Comparator.comparingInt(e -> e.getValue().height()))
                .orElseThrow()
                .getKey();
    }

    private static void supprimer(Path repertoire) {
        if (repertoire == null) {
            return;
        }
        try (Stream<Path> chemins = Files.walk(repertoire)) {
            chemins.sorted(Comparator.reverseOrder()).forEach(chemin -> {
                try {
                    Files.deleteIfExists(chemin);
                } catch (IOException ignore) {
                    // Un fichier temporaire resté ne justifie pas de faire échouer le traitement.
                }
            });
        } catch (IOException e) {
            log.warn("Nettoyage incomplet de {} : {}", repertoire, e.getMessage());
        }
    }

    /** Durée maximale acceptée, exposée pour les messages d'erreur. */
    public Duration dureeMaximale() {
        return mediaProperties.maxDuration();
    }
}
