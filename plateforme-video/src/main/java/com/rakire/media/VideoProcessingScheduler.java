package com.rakire.media;

import com.rakire.domain.enums.VideoStatus;
import com.rakire.domain.video.Video;
import com.rakire.repository.VideoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Déclenche le traitement des vidéos en attente, une par une.
 *
 * <p>Séparé de {@link VideoProcessingJob} pour une raison précise : {@code traiterUneVideo}
 * est {@code @Transactional}, et une méthode transactionnelle appelée depuis sa propre
 * classe ne passe pas par le proxy Spring. La boucle vivait auparavant dans le job, si bien
 * que <strong>chaque vidéo était traitée hors transaction</strong> : les fichiers partaient
 * bien vers le stockage, mais le passage en {@code PUBLISHED} n'était jamais écrit, et la
 * même vidéo revenait au passage suivant — indéfiniment.
 *
 * <p>C'est l'inverse du découpage retenu ailleurs, où l'étape transactionnelle est extraite
 * du job : ici le travail porte huit dépendances et la boucle trois lignes. On déplace donc
 * la boucle, pas le travail.
 */
@Component
public class VideoProcessingScheduler {

    private static final Logger log = LoggerFactory.getLogger(VideoProcessingScheduler.class);

    /** Par passage : borne le travail d'une exécution, le reste attend la suivante. */
    private static final int PAR_PASSAGE = 5;

    /** Un seul passage à la fois : le transcodage est long et gourmand. */
    private final AtomicBoolean enCours = new AtomicBoolean(false);

    private final VideoRepository videos;
    private final VideoProcessingJob traitement;

    public VideoProcessingScheduler(VideoRepository videos, VideoProcessingJob traitement) {
        this.videos = videos;
        this.traitement = traitement;
    }

    @Scheduled(fixedDelayString = "PT30S")
    public void traiterLesVideosEnAttente() {
        if (!enCours.compareAndSet(false, true)) {
            return;   // le passage précédent dure encore
        }
        try {
            for (Video video : videos.findByStatus(VideoStatus.PROCESSING,
                    PageRequest.of(0, PAR_PASSAGE))) {
                try {
                    traitement.traiterUneVideo(video.getId());
                } catch (RuntimeException e) {
                    // Une vidéo qui échoue ne doit pas arrêter les suivantes.
                    log.warn("Vidéo {} non traitée : {}", video.getId(), e.toString());
                }
            }
        } finally {
            enCours.set(false);
        }
    }
}
