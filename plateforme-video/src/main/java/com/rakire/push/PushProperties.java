package com.rakire.push;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Réglages des notifications push.
 *
 * @param title           titre affiché par le système, en tête de chaque notification
 * @param projectId       identifiant du projet Firebase
 * @param credentialsPath chemin du fichier de compte de service. <strong>Jamais commité</strong> :
 *                        chemin local en développement, secret monté en production (règle 4.4)
 * @param timeout         délai maximal d'un appel à FCM
 */
@ConfigurationProperties(prefix = "app.push")
public record PushProperties(String title, String projectId, String credentialsPath, Duration timeout) {

    public PushProperties {
        if (title == null || title.isBlank()) {
            throw new IllegalStateException("app.push.title est obligatoire");
        }
        if (timeout == null || timeout.isZero() || timeout.isNegative()) {
            throw new IllegalStateException("app.push.timeout est obligatoire et doit être positif");
        }
        // projectId et credentialsPath ne sont exigés que par le profil fcm : sans eux,
        // l'application démarre et se passe simplement de push.
    }
}
