package com.rakire.transcription;

import com.rakire.domain.enums.SubtitleSource;
import com.rakire.domain.transcription.TranscriptionJob;
import com.rakire.domain.video.Video;
import com.rakire.domain.video.VideoSubtitle;
import com.rakire.domain.video.VideoSubtitleId;
import com.rakire.media.Transcoder;
import com.rakire.repository.TranscriptionJobRepository;
import com.rakire.repository.VideoRepository;
import com.rakire.repository.VideoSubtitleRepository;
import com.rakire.storage.ObjectStorage;
import com.rakire.storage.StorageProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Transcription d'une vidéo : choix du fournisseur, budget, sous-titres.
 *
 * <p>Se déroule <strong>après</strong> la publication : la vidéo est visible même si la
 * transcription échoue ou n'a jamais lieu. Les sous-titres sont un plus, pas une condition.
 */
@Service
public class TranscriptionService {

    private static final Logger log = LoggerFactory.getLogger(TranscriptionService.class);

    private final List<TranscriptionProvider> providers;
    private final TranscriptionProperties properties;
    private final TranscriptionJobRepository jobs;
    private final TranscriptionUsage usage;
    private final VideoRepository videos;
    private final VideoSubtitleRepository subtitles;
    private final ObjectStorage storage;
    private final StorageProperties storageProperties;
    private final Transcoder transcoder;
    private final Clock clock;

    public TranscriptionService(List<TranscriptionProvider> providers, TranscriptionProperties properties,
                                TranscriptionJobRepository jobs, TranscriptionUsage usage,
                                VideoRepository videos, VideoSubtitleRepository subtitles,
                                ObjectStorage storage, StorageProperties storageProperties,
                                Transcoder transcoder, Clock clock) {
        this.providers = providers;
        this.properties = properties;
        this.jobs = jobs;
        this.usage = usage;
        this.videos = videos;
        this.subtitles = subtitles;
        this.storage = storage;
        this.storageProperties = storageProperties;
        this.transcoder = transcoder;
        this.clock = clock;
    }

    /**
     * Inscrit une vidéo à la transcription, si une langue couverte est déclarée.
     *
     * <p>Aucun fournisseur ne couvre le mooré ni le dioula aujourd'hui : ces vidéos ne sont
     * simplement pas inscrites, plutôt que d'échouer en boucle.
     */
    @Transactional
    public void planifier(Video video) {
        if (!properties.enabled() || video.getDurationMs() == null) {
            return;
        }
        String langue = video.getLanguage();
        if (fournisseurPour(langue).isEmpty()) {
            log.debug("Aucun fournisseur de transcription pour « {} » : vidéo {} non inscrite",
                    langue, video.getId());
            return;
        }
        int secondes = video.getDurationMs() / 1000;
        if (secondes > properties.maxDuration().toSeconds()) {
            log.info("Vidéo {} trop longue pour la transcription ({} s)", video.getId(), secondes);
            return;
        }
        jobs.save(new TranscriptionJob(video.getId(), langue, secondes));
    }

    /**
     * Exécute un travail. Une transaction par vidéo : l'échec de l'une n'annule pas les
     * autres.
     */
    @Transactional
    public void executer(TranscriptionJob job) {
        Instant maintenant = Instant.now(clock);
        Path audio = null;
        try {
            Video video = videos.findById(job.getVideoId()).orElse(null);
            if (video == null) {
                job.reussi(maintenant);   // vidéo disparue : rien à transcrire
                return;
            }
            TranscriptionProvider fournisseur = fournisseurPour(job.getLanguage())
                    .orElseThrow(() -> new IllegalStateException("Aucun fournisseur pour " + job.getLanguage()));

            consommerLeBudget(job.getDurationSeconds());

            URI source = storage.presignGet(storageProperties.uploadsBucket(), video.getOriginalKey(),
                    storageProperties.presignTtl());
            audio = transcoder.extractAudio(source, Files.createTempFile("audio-" + job.getVideoId(), ".mp3"));

            TranscriptionProvider.Transcription resultat = fournisseur.transcribe(audio, job.getLanguage());

            if (resultat.aDesSousTitres()) {
                enregistrerLesSousTitres(video, job.getLanguage(), resultat.vtt());
            } else {
                log.info("Vidéo {} : transcription sans horodatage, aucun sous-titre produit",
                        job.getVideoId());
            }
            if (resultat.text() != null) {
                video.setTranscript(resultat.text());
            }

            job.reussi(maintenant);
            log.info("Vidéo {} transcrite par {}", job.getVideoId(), fournisseur.name());

        } catch (RuntimeException | IOException e) {
            job.echoue(e.getMessage(), maintenant, properties.retryBackoff(), properties.maxAttempts());
            if (job.abandonne(properties.maxAttempts())) {
                log.error("Transcription abandonnée pour {} après {} tentatives : {}",
                        job.getVideoId(), job.getAttempts(), e.getMessage());
            } else {
                log.warn("Transcription en échec pour {} (tentative {}), nouvelle tentative le {} : {}",
                        job.getVideoId(), job.getAttempts(), job.getNextAttemptAt(), e.getMessage());
            }
        } finally {
            supprimer(audio);
        }
    }

    /**
     * Dépose le fichier WebVTT et enregistre le sous-titre.
     *
     * <p>Source {@code AUTO} : le créateur pourra le corriger, et la distinction avec un
     * sous-titre rédigé à la main doit rester visible — une transcription automatique se
     * trompe, surtout sur des noms propres ou des passages en langue nationale.
     */
    private void enregistrerLesSousTitres(Video video, String langue, String vtt) {
        String cle = "videos/" + video.getId() + "/subtitles/" + langue + ".vtt";
        String bucket = video.getVisibility() == com.rakire.domain.enums.VideoVisibility.PUBLIC
                ? storageProperties.mediaBucket()
                : storageProperties.privateMediaBucket();

        storage.put(bucket, cle, vtt.getBytes(StandardCharsets.UTF_8), "text/vtt");

        VideoSubtitle sousTitre = new VideoSubtitle();
        sousTitre.setId(new VideoSubtitleId(video.getId(), langue));
        sousTitre.setVttKey(cle);
        sousTitre.setSource(SubtitleSource.AUTO);
        subtitles.save(sousTitre);
    }

    /**
     * Impute la durée au budget du mois, et refuse si le plafond est atteint.
     *
     * <p>Imputé <strong>avant</strong> l'appel : un plafond vérifié après coup ne protège
     * de rien. Le compteur vit en base et non en mémoire — un plafond mensuel remis à zéro
     * à chaque redémarrage ne serait pas un plafond.
     */
    private void consommerLeBudget(int secondes) {
        LocalDate mois = LocalDate.now(clock).withDayOfMonth(1);
        long apres = usage.consommer(mois, secondes);
        if (apres > properties.monthlySeconds()) {
            throw new IllegalStateException("Budget mensuel de transcription atteint ("
                    + properties.monthlyMinutes() + " min)");
        }
    }

    private Optional<TranscriptionProvider> fournisseurPour(String langue) {
        return providers.stream().filter(p -> p.supports(langue)).findFirst();
    }

    private static void supprimer(Path fichier) {
        if (fichier == null) {
            return;
        }
        try {
            Files.deleteIfExists(fichier);
        } catch (IOException e) {
            // L'audio extrait est une donnée personnelle : sa persistance mérite une alerte.
            log.warn("Fichier audio temporaire non supprimé : {}", fichier);
        }
    }

    /** Recul restant avant la prochaine tentative, exposé pour les journaux. */
    public Duration reculDeBase() {
        return properties.retryBackoff();
    }
}
