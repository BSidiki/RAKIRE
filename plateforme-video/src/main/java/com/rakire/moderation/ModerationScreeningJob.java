package com.rakire.moderation;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Déclenche le pré-tri de la file de modération.
 *
 * <p>Un job et non un appel dans la mutation : signaler un contenu ne doit pas attendre la
 * réponse d'un service tiers. Un signalement doit partir instantanément, sur un réseau
 * lent comme sur un bon.
 *
 * <p>L'analyse elle-même vit dans {@link ModerationScreeningSteps}, <strong>un autre
 * bean</strong> : écrite ici, sa méthode transactionnelle serait contournée par le proxy
 * Spring.
 */
@Component
public class ModerationScreeningJob {

    private static final Logger log = LoggerFactory.getLogger(ModerationScreeningJob.class);

    private final ModerationScreeningSteps etapes;

    public ModerationScreeningJob(ModerationScreeningSteps etapes) {
        this.etapes = etapes;
    }

    @Scheduled(fixedDelayString = "PT30S")
    public void analyserLesSignalementsRecents() {
        int analyses = analyser();
        if (analyses > 0) {
            log.debug("{} signalement(s) pré-trié(s)", analyses);
        }
        // Puis les publications récentes, si l'analyse à la publication est activée (R42).
        int publications = etapes.analyserLesPublications();
        if (publications > 0) {
            log.debug("{} publication(s) analysée(s)", publications);
        }
    }

    /** @return le nombre de cibles effectivement analysées */
    public int analyser() {
        return etapes.analyser();
    }
}
