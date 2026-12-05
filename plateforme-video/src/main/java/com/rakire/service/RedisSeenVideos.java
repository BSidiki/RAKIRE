package com.rakire.service;

import com.rakire.redis.RedisFeatures;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Mémoire des vidéos vues, partagée par toutes les instances.
 *
 * <p>Un ensemble ordonné par instant de visionnage, et non un simple ensemble : il permet
 * de <strong>ne garder que les plus récentes</strong>. Sans cette coupe, un gros
 * consommateur accumulerait des dizaines de milliers d'identifiants pendant la durée de
 * rétention, et la mémoire de Redis suivrait.
 *
 * <p>Les trois opérations d'écriture — ajout, coupe, expiration — tiennent dans un seul
 * script : séparées, une panne entre l'ajout et l'expiration laisserait une clé éternelle,
 * exactement le défaut que l'on corrige côté limitation de débit.
 *
 * <p>Toute erreur est avalée : ne pas savoir ce qui a déjà été vu dégrade le fil, mais
 * l'empêcher de répondre serait bien pire. C'est un cache, pas une source de vérité.
 */
@Component
@Primary
@ConditionalOnProperty(prefix = "app.redis", name = "enabled", havingValue = "true")
public class RedisSeenVideos implements SeenVideos {

    private static final Logger log = LoggerFactory.getLogger(RedisSeenVideos.class);

    /** ARGV[1] instant, ARGV[2] rétention en ms, ARGV[3] nombre maximal, puis les identifiants. */
    private static final RedisScript<Void> MARQUER = new DefaultRedisScript<>("""
            for i = 4, #ARGV do
              redis.call('ZADD', KEYS[1], ARGV[1], ARGV[i])
            end
            redis.call('ZREMRANGEBYRANK', KEYS[1], 0, -1 - tonumber(ARGV[3]))
            redis.call('PEXPIRE', KEYS[1], ARGV[2])
            """, Void.class);

    private final StringRedisTemplate redis;
    private final RedisFeatures features;
    private final FeedProperties properties;

    public RedisSeenVideos(StringRedisTemplate redis, RedisFeatures features, FeedProperties properties) {
        this.redis = redis;
        this.features = features;
        this.properties = properties;
    }

    @Override
    public void marquer(UUID spectateur, Collection<UUID> videos) {
        if (spectateur == null || videos == null || videos.isEmpty()) {
            return;
        }
        List<String> arguments = new java.util.ArrayList<>(videos.size() + 3);
        arguments.add(String.valueOf(System.currentTimeMillis()));
        arguments.add(String.valueOf(properties.seenRetention().toMillis()));
        arguments.add(String.valueOf(properties.maxSeen()));
        videos.forEach(id -> arguments.add(id.toString()));
        try {
            redis.execute(MARQUER, List.of(cle(spectateur)), arguments.toArray());
        } catch (RuntimeException e) {
            log.warn("Vidéos vues non mémorisées : {}", e.getMessage());
        }
    }

    @Override
    public Set<UUID> dejaVues(UUID spectateur) {
        if (spectateur == null) {
            return Set.of();
        }
        try {
            Set<String> valeurs = redis.opsForZSet().range(cle(spectateur), 0, -1);
            if (valeurs == null || valeurs.isEmpty()) {
                return Set.of();
            }
            return valeurs.stream().map(UUID::fromString).collect(Collectors.toUnmodifiableSet());
        } catch (RuntimeException e) {
            log.warn("Mémoire des vues illisible, le fil peut répéter des vidéos : {}", e.getMessage());
            return Set.of();
        }
    }

    private String cle(UUID spectateur) {
        return features.key("vues", spectateur.toString());
    }
}
