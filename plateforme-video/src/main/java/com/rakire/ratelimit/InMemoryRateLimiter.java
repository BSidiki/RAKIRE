package com.rakire.ratelimit;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Compteurs de débit en mémoire, à fenêtre fixe.
 *
 * <p><strong>Mémoire bornée dans les deux dimensions</strong> : les entrées expirent après
 * la plus longue fenêtre configurée, et leur nombre est plafonné par
 * {@code app.rate-limit.max-tracked-keys}. Sans ces deux bornes, un attaquant balayant les
 * adresses IPv6 créerait une entrée par requête et ferait tomber le serveur par
 * épuisement mémoire — la protection deviendrait elle-même le vecteur d'attaque.
 *
 * <p>Quand le plafond est atteint, Caffeine évince les entrées les moins utiles : une
 * éviction rend du quota à l'adresse évincée, ce qui est le bon compromis (on préfère
 * laisser passer quelques requêtes plutôt que refuser tout le monde).
 *
 * <p>Fenêtre fixe et non glissante : un client peut donc consommer deux fenêtres pleines à
 * cheval sur une bordure. C'est accepté ici — le budget global des SMS ferme cette porte —
 * et cela garde des compteurs simples, prévisibles et testables.
 */
@Component
public class InMemoryRateLimiter implements RateLimiter {

    /** Compteur d'une fenêtre. Muté sous le verrou de segment de Caffeine (voir compute). */
    private static final class Window {
        private Instant startedAt;
        private long count;

        Window(Instant startedAt) {
            this.startedAt = startedAt;
            this.count = 0;
        }
    }

    private final Cache<String, Window> windows;
    private final Clock clock;

    public InMemoryRateLimiter(RateLimitProperties properties, Clock clock) {
        this.clock = clock;
        this.windows = Caffeine.newBuilder()
                .maximumSize(properties.maxTrackedKeys())
                .expireAfterWrite(properties.retention())
                .build();
    }

    @Override
    public Decision tryConsume(String key, RateLimitProperties.Quota quota) {
        Instant now = clock.instant();

        // compute() est atomique par clé : deux requêtes simultanées ne peuvent pas
        // lire le même compteur et écrire chacune la même valeur incrémentée.
        Window window = windows.asMap().compute(key, (k, existing) -> {
            Window current = existing;
            if (current == null || !now.isBefore(current.startedAt.plus(quota.window()))) {
                current = new Window(now);
            }
            current.count++;
            return current;
        });

        long used = window.count;
        boolean allowed = used <= quota.limit();
        Duration retryAfter = Duration.between(now, window.startedAt.plus(quota.window()));
        if (retryAfter.isNegative()) {
            retryAfter = Duration.ZERO;
        }
        return new Decision(allowed, used, quota.limit(), retryAfter);
    }

    /**
     * Nombre de clés actuellement suivies.
     *
     * <p>Sert à vérifier que la mémoire reste bornée, et fera une métrique utile le jour où
     * l'on branchera la supervision : une valeur collée au plafond signale soit un plafond
     * trop bas, soit un balayage d'adresses en cours.
     */
    public long trackedKeys() {
        windows.cleanUp();   // Caffeine évince de façon différée
        return windows.estimatedSize();
    }
}
