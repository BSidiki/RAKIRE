package com.rakire.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "app.auth")
public record AuthProperties(
        String issuer,
        String jwtSecret,
        String otpPepper,
        Duration accessTokenTtl,
        Duration refreshTokenTtl,
        Duration otpTtl,
        int otpMaxAttempts,
        Duration otpResendDelay,
        int otpMaxPerHour,
        /** Âge minimum à l'inscription. */
        int minAge,
        /** En dessous de cet âge, la messagerie privée est limitée aux abonnements mutuels. */
        int minMessagingAge,
        /**
         * Âge minimum pour diffuser en direct.
         *
         * <p>Plus élevé que le reste : un direct ne se rattrape pas. Ce qui y est dit est
         * vu avant qu'un modérateur puisse intervenir, et rien ne permet de le retirer
         * après coup.
         */
        int minLiveAge,
        /**
         * Âge minimum pour dépenser de l'argent réel : acheter des pièces, offrir des
         * cadeaux. Un mineur regarde, aime, commente, mais ne dépense pas.
         */
        int minSpendingAge
) {

    /**
     * Les seuils d'âge sont validés au démarrage : laissés à zéro, ils désactiveraient
     * silencieusement une protection, ce qui est exactement l'incident R1.
     */
    public AuthProperties {
        if (minAge <= 0) {
            throw new IllegalStateException("app.auth.min-age doit être renseigné et positif");
        }
        if (minLiveAge <= 0) {
            throw new IllegalStateException("app.auth.min-live-age doit être renseigné et positif");
        }
        if (minSpendingAge <= 0) {
            throw new IllegalStateException("app.auth.min-spending-age doit être renseigné et positif");
        }
        if (minMessagingAge <= 0) {
            throw new IllegalStateException("app.auth.min-messaging-age doit être renseigné et positif");
        }
    }
}
