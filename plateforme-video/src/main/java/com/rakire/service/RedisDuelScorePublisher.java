package com.rakire.service;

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
import java.util.UUID;

/**
 * Diffusion des scores à travers toutes les instances, par Redis Pub/Sub.
 *
 * <p>Un duel est le moment où la plateforme rassemble le plus de monde au même endroit :
 * c'est précisément là que les spectateurs sont répartis sur toutes les instances. Sans
 * cela, le score paraîtrait figé pour une partie d'entre eux (R26).
 *
 * <p>Comme pour les notifications, publier consiste à écrire sur le canal, et rien d'autre.
 * Redis renvoie le message à toutes les instances, y compris l'émettrice, si bien qu'il
 * n'existe qu'un seul chemin de distribution.
 */
@Component
@Primary
@ConditionalOnProperty(prefix = "app.redis", name = "enabled", havingValue = "true")
public class RedisDuelScorePublisher implements DuelScorePublisher, MessageListener {

    private static final Logger log = LoggerFactory.getLogger(RedisDuelScorePublisher.class);

    private static final String CANAL = "duels";

    private final StringRedisTemplate redis;
    private final InMemoryDuelScorePublisher local;
    private final String canal;

    public RedisDuelScorePublisher(StringRedisTemplate redis, RedisFeatures features,
                                   InMemoryDuelScorePublisher local,
                                   RedisMessageListenerContainer ecoute) {
        this.redis = redis;
        this.local = local;
        this.canal = features.channel(CANAL);
        ecoute.addMessageListener(this, new ChannelTopic(this.canal));
    }

    @Override
    public void publish(UUID duelId) {
        try {
            redis.convertAndSend(canal, duelId.toString());
        } catch (RuntimeException e) {
            // Mieux vaut servir les spectateurs de cette instance que personne.
            log.warn("Score de duel non diffusé, distribution locale seulement : {}", e.getMessage());
            local.publish(duelId);
        }
    }

    @Override
    public Flux<UUID> forDuel(UUID duelId) {
        return local.forDuel(duelId);
    }

    @Override
    public void onMessage(org.springframework.data.redis.connection.Message message, byte[] motif) {
        try {
            local.publish(UUID.fromString(new String(message.getBody(), StandardCharsets.UTF_8)));
        } catch (RuntimeException e) {
            // Un message illisible ne doit pas interrompre l'écoute du canal.
            log.warn("Message de score illisible, ignoré : {}", e.getMessage());
        }
    }
}
