package com.rakire.ratelimit;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;
import java.util.Objects;

/**
 * Réglages de la limitation de débit, tous pilotés par {@code application.yml}.
 *
 * <p>Aucune valeur par défaut en Java : une propriété oubliée fait échouer le démarrage
 * avec un message explicite, plutôt que de désactiver silencieusement une protection.
 * C'est la leçon de R1, où un {@code minAge} à 0 avait neutralisé le contrôle d'âge.
 */
@ConfigurationProperties(prefix = "app.rate-limit")
public record RateLimitProperties(
        boolean enabled,
        /** Proxys de confiance (adresses ou CIDR). Seules ces sources autorisent X-Forwarded-For. */
        List<String> trustedProxies,
        /** Plafond du nombre de clés suivies : borne la mémoire, quoi qu'il arrive. */
        int maxTrackedKeys,
        Quota requestOtpPerIp,
        Quota requestOtpPerNetwork,
        Quota verifyOtpPerIp,
        /** Demandes d'URL d'envoi, par utilisateur connecté. */
        Quota uploadPerUser,
        /** Lots de visionnages, par adresse : la mutation est publique, donc exposée. */
        Quota recordViewsPerIp,
        SmsBudget smsBudget
) {

    public RateLimitProperties {
        require(trustedProxies, "app.rate-limit.trusted-proxies (liste vide acceptée)");
        require(requestOtpPerIp, "app.rate-limit.request-otp-per-ip");
        require(requestOtpPerNetwork, "app.rate-limit.request-otp-per-network");
        require(verifyOtpPerIp, "app.rate-limit.verify-otp-per-ip");
        require(uploadPerUser, "app.rate-limit.upload-per-user");
        require(recordViewsPerIp, "app.rate-limit.record-views-per-ip");
        require(smsBudget, "app.rate-limit.sms-budget");
        if (maxTrackedKeys <= 0) {
            throw new IllegalStateException("app.rate-limit.max-tracked-keys doit être positif");
        }
    }

    /** Durée de rétention du cache : au moins la plus longue fenêtre configurée. */
    public Duration retention() {
        return List.of(requestOtpPerIp.window(), requestOtpPerNetwork.window(),
                        verifyOtpPerIp.window(), uploadPerUser.window(),
                        recordViewsPerIp.window(), smsBudget.window()).stream()
                .max(Duration::compareTo)
                .orElseThrow();
    }

    public record Quota(int limit, Duration window) {
        public Quota {
            if (limit <= 0 || window == null || window.isZero() || window.isNegative()) {
                throw new IllegalStateException("Quota invalide : limite et fenêtre doivent être positives");
            }
        }
    }

    /**
     * Budget global d'envois de SMS, toutes destinations confondues : dernier rempart
     * contre une facture imprévue si les limites par IP sont contournées.
     *
     * @param alertAt fraction du budget à partir de laquelle on journalise une alerte (0.8 = 80 %)
     */
    public record SmsBudget(int limit, Duration window, double alertAt) {
        public SmsBudget {
            if (limit <= 0 || window == null || window.isZero() || window.isNegative()) {
                throw new IllegalStateException("app.rate-limit.sms-budget : limite et fenêtre doivent être positives");
            }
            if (alertAt <= 0 || alertAt > 1) {
                throw new IllegalStateException("app.rate-limit.sms-budget.alert-at doit être dans ]0, 1]");
            }
        }
    }

    private static void require(Object value, String property) {
        Objects.requireNonNull(value, () -> "Propriété manquante : " + property);
    }
}
