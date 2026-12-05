package com.rakire.ratelimit;

import java.time.Duration;

/**
 * Compteur de débit par clé.
 *
 * <p>L'implémentation en mémoire convient tant que l'application tourne en une seule
 * instance. Avec plusieurs réplicas, chacun tiendrait ses propres compteurs et le quota
 * effectif serait multiplié par le nombre d'instances : il faudra alors une implémentation
 * Redis (voir R14 dans docs/RISQUES.md). Cette interface existe pour que ce remplacement
 * ne touche pas au code métier.
 */
public interface RateLimiter {

    /**
     * Consomme une unité du quota associé à la clé.
     *
     * @param quota limite et fenêtre applicables à cet appel
     * @return la décision, y compris quand elle est négative : l'appelant a besoin du
     *         compteur pour journaliser une alerte avant d'atteindre la limite
     */
    Decision tryConsume(String key, RateLimitProperties.Quota quota);

    /**
     * @param allowed    l'appel est-il autorisé
     * @param used       nombre d'unités consommées dans la fenêtre, celle-ci comprise
     * @param limit      limite applicable
     * @param retryAfter délai avant la réouverture de la fenêtre
     */
    record Decision(boolean allowed, long used, long limit, Duration retryAfter) {

        /** Fraction du quota déjà consommée, entre 0 et 1 (et au-delà si la limite est dépassée). */
        public double usedFraction() {
            return limit <= 0 ? 1 : (double) used / limit;
        }
    }
}
