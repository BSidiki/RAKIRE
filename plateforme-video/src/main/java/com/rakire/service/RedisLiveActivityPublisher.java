package com.rakire.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rakire.redis.RedisFeatures;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;

/**
 * Événements et spectateurs d'un live, partagés par toutes les instances.
 *
 * <p>Un live est le moment où le plus de monde regarde la même chose en même temps, donc
 * celui où les spectateurs sont le plus répartis sur les serveurs. Sans partage, le chat
 * serait coupé en autant de salons qu'il y a d'instances, et le compteur de spectateurs
 * n'annoncerait qu'une fraction du public (R26).
 *
 * <p><strong>L'événement voyage entier</strong>, contrairement aux notifications et aux
 * messages privés où seul l'identifiant circule : le chat d'un live n'est pas persisté, il
 * n'y a donc rien à recharger. C'est acceptable parce qu'un chat de live est public — rien
 * de confidentiel ne transite par le canal.
 *
 * <p>Le compteur de spectateurs porte une <strong>expiration</strong> : une instance qui
 * tombe emporte ses décréments, et le compteur resterait gonflé pour toujours. Il est
 * reposé à chaque arrivée, si bien qu'un live actif ne l'atteint jamais.
 */
@Component
@Primary
@ConditionalOnProperty(prefix = "app.redis", name = "enabled", havingValue = "true")
public class RedisLiveActivityPublisher implements LiveActivityPublisher, MessageListener {

    private static final Logger log = LoggerFactory.getLogger(RedisLiveActivityPublisher.class);

    private static final String CANAL = "lives";

    /** Au-delà, un live sans arrivée est considéré comme fini et son compteur s'efface. */
    private static final Duration FRAICHEUR = Duration.ofHours(12);

    private final StringRedisTemplate redis;
    private final RedisFeatures features;
    private final InMemoryLiveActivityPublisher local;
    private final ObjectMapper json;
    private final String canal;

    public RedisLiveActivityPublisher(StringRedisTemplate redis, RedisFeatures features,
                                      InMemoryLiveActivityPublisher local, ObjectMapper json,
                                      RedisMessageListenerContainer ecoute) {
        this.redis = redis;
        this.features = features;
        this.local = local;
        this.json = json;
        this.canal = features.channel(CANAL);
        ecoute.addMessageListener(this, new ChannelTopic(this.canal));
    }

    @Override
    public void publish(LiveActivity activite) {
        try {
            redis.convertAndSend(canal, json.writeValueAsString(activite));
        } catch (Exception e) {
            // Mieux vaut animer le salon de cette instance que de le laisser muet.
            log.warn("Événement de live non diffusé, distribution locale seulement : {}",
                    e.getMessage());
            local.publish(activite);
        }
    }

    @Override
    public Flux<LiveActivity> forLive(UUID liveId) {
        return local.forLive(liveId);
    }

    @Override
    public int arrivee(UUID liveId) {
        try {
            Long total = redis.opsForValue().increment(cle(liveId));
            redis.expire(cle(liveId), FRAICHEUR);
            return total == null ? 0 : total.intValue();
        } catch (RuntimeException e) {
            log.warn("Compteur de spectateurs indisponible : {}", e.getMessage());
            return local.arrivee(liveId);
        }
    }

    @Override
    public int depart(UUID liveId) {
        try {
            Long total = redis.opsForValue().decrement(cle(liveId));
            // Un décrément de trop — reconnexion mal comptée, instance disparue — ne doit
            // pas afficher un nombre négatif de spectateurs.
            return total == null ? 0 : Math.max(total.intValue(), 0);
        } catch (RuntimeException e) {
            log.warn("Compteur de spectateurs indisponible : {}", e.getMessage());
            return local.depart(liveId);
        }
    }

    @Override
    public int spectateurs(UUID liveId) {
        try {
            String valeur = redis.opsForValue().get(cle(liveId));
            return valeur == null ? 0 : Math.max(Integer.parseInt(valeur), 0);
        } catch (RuntimeException e) {
            return local.spectateurs(liveId);
        }
    }

    @Override
    public void onMessage(org.springframework.data.redis.connection.Message message, byte[] motif) {
        try {
            local.publish(json.readValue(new String(message.getBody(), StandardCharsets.UTF_8),
                    LiveActivity.class));
        } catch (Exception e) {
            // Un message illisible ne doit pas interrompre l'écoute du canal.
            log.warn("Événement de live illisible, ignoré : {}", e.getMessage());
        }
    }

    private String cle(UUID liveId) {
        return features.key("live:spectateurs", liveId.toString());
    }
}
