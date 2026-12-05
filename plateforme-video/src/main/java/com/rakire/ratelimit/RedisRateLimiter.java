package com.rakire.ratelimit;

import com.rakire.redis.RedisFeatures;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

/**
 * Compteurs de débit partagés entre toutes les instances.
 *
 * <p>Remplace {@link InMemoryRateLimiter} dès que {@code app.redis.enabled} est vrai. Avec
 * des compteurs locaux, chaque réplica tient les siens : le quota effectif est multiplié
 * par le nombre d'instances, et le budget de SMS avec lui (R14).
 *
 * <p><strong>Incrément et expiration dans un seul script</strong>, donc dans une seule
 * opération atomique. Envoyées séparément, un incident entre les deux commandes laisse une
 * clé sans expiration : le compteur ne redescend alors jamais et l'adresse — ou le budget
 * global de SMS, qui est une clé unique pour toute la plateforme — reste bloquée
 * indéfiniment. C'est le mode de panne le plus coûteux de ce composant, et il ne se
 * manifesterait qu'en production, longtemps après.
 *
 * <p><strong>Si Redis est injoignable, on bascule sur les compteurs locaux</strong> plutôt
 * que de choisir entre laisser tout passer et tout refuser. Laisser passer ouvrirait la
 * porte à la fraude au SMS surtaxé pendant toute la panne ; tout refuser empêcherait
 * quiconque de se connecter. Un quota par instance est imparfait, mais c'est exactement la
 * protection que l'application avait avant cette étape.
 */
@Component
@Primary
@ConditionalOnProperty(prefix = "app.redis", name = "enabled", havingValue = "true")
public class RedisRateLimiter implements RateLimiter {

    private static final Logger log = LoggerFactory.getLogger(RedisRateLimiter.class);

    /**
     * Renvoie le compteur après incrément et le temps restant, en millisecondes.
     *
     * <p>L'expiration n'est posée qu'à la première unité : la reposer à chaque appel
     * transformerait la fenêtre fixe en fenêtre glissante sans fin, et un client régulier
     * ne verrait jamais son compteur repartir de zéro.
     */
    private static final RedisScript<List> INCREMENTER = new DefaultRedisScript<>("""
            local compteur = redis.call('INCR', KEYS[1])
            if compteur == 1 then
              redis.call('PEXPIRE', KEYS[1], ARGV[1])
            end
            return {compteur, redis.call('PTTL', KEYS[1])}
            """, List.class);

    private final StringRedisTemplate redis;
    private final RedisFeatures features;
    private final InMemoryRateLimiter secours;

    public RedisRateLimiter(StringRedisTemplate redis, RedisFeatures features,
                            InMemoryRateLimiter secours) {
        this.redis = redis;
        this.features = features;
        this.secours = secours;
    }

    @Override
    public Decision tryConsume(String key, RateLimitProperties.Quota quota) {
        long fenetreMs = quota.window().toMillis();
        try {
            List<?> resultat = redis.execute(INCREMENTER, List.of(features.key("debit", key)),
                    String.valueOf(fenetreMs));
            if (resultat == null || resultat.size() < 2) {
                return dégradé(key, quota, null);
            }
            long utilise = ((Number) resultat.get(0)).longValue();
            long resteMs = ((Number) resultat.get(1)).longValue();
            // PTTL rend une valeur négative si la clé a expiré entre l'incrément et la
            // lecture, ou si elle n'a pas d'expiration : la fenêtre entière est alors le
            // majorant honnête du délai d'attente.
            Duration attente = Duration.ofMillis(resteMs < 0 ? fenetreMs : resteMs);
            return new Decision(utilise <= quota.limit(), utilise, quota.limit(), attente);
        } catch (RuntimeException e) {
            return dégradé(key, quota, e);
        }
    }

    private Decision dégradé(String key, RateLimitProperties.Quota quota, RuntimeException cause) {
        log.warn("Redis injoignable pour la limitation de débit, bascule sur les compteurs locaux "
                + "(quota par instance) : {}", cause == null ? "réponse inattendue" : cause.getMessage());
        return secours.tryConsume(key, quota);
    }
}
