package com.rakire.moderation;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Réglages du pré-tri automatique.
 *
 * @param screenOnPublish analyser les contenus publics <strong>dès leur publication</strong>,
 *                        et non plus seulement après un signalement (R42). Désactivé par
 *                        défaut : cela envoie tous les commentaires, légendes et
 *                        transcriptions publics à un fournisseur hors du Burkina, ce qui
 *                        relève de l'avis de la CIL (R16). À activer en production une fois
 *                        cet avis obtenu.
 * @param window          fenêtre de rattrapage : un contenu plus ancien n'est plus analysé à
 *                        la publication — il reste couvert par le signalement
 * @param commentsPerPass commentaires analysés par passage, pour borner les appels
 * @param videosPerPass   vidéos analysées par passage
 */
@ConfigurationProperties(prefix = "app.moderation")
public record ModerationProperties(boolean screenOnPublish, Duration window,
                                   Integer commentsPerPass, Integer videosPerPass) {

    public ModerationProperties {
        if (window == null || window.isZero() || window.isNegative()) {
            window = Duration.ofHours(24);
        }
        if (commentsPerPass == null || commentsPerPass <= 0) {
            commentsPerPass = 30;
        }
        if (videosPerPass == null || videosPerPass <= 0) {
            videosPerPass = 10;
        }
    }
}
