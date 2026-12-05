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
 * Diffusion des statuts vidéo à travers toutes les instances, par Redis Pub/Sub.
 *
 * <p>Le transcodage tourne sur une instance ; l'auteur qui attend de savoir si sa vidéo est
 * publiée peut être connecté à n'importe quelle autre. Publier consiste à écrire sur le
 * canal : Redis renvoie le message à toutes les instances, émettrice comprise.
 */
@Component
@Primary
@ConditionalOnProperty(prefix = "app.redis", name = "enabled", havingValue = "true")
public class RedisVideoStatusPublisher implements VideoStatusPublisher, MessageListener {

    private static final Logger log = LoggerFactory.getLogger(RedisVideoStatusPublisher.class);

    private static final String CANAL = "videos-statut";

    private final StringRedisTemplate redis;
    private final InMemoryVideoStatusPublisher local;
    private final String canal;

    public RedisVideoStatusPublisher(StringRedisTemplate redis, RedisFeatures features,
                                   InMemoryVideoStatusPublisher local,
                                   RedisMessageListenerContainer ecoute) {
        this.redis = redis;
        this.local = local;
        this.canal = features.channel(CANAL);
        ecoute.addMessageListener(this, new ChannelTopic(this.canal));
    }

    @Override
    public void publish(UUID videoId) {
        try {
            redis.convertAndSend(canal, videoId.toString());
        } catch (RuntimeException e) {
            // Mieux vaut servir les spectateurs de cette instance que personne.
            log.warn("Statut vidéo non diffusé, distribution locale seulement : {}", e.getMessage());
            local.publish(videoId);
        }
    }

    @Override
    public Flux<UUID> forVideo(UUID videoId) {
        return local.forVideo(videoId);
    }

    @Override
    public void onMessage(org.springframework.data.redis.connection.Message message, byte[] motif) {
        try {
            local.publish(UUID.fromString(new String(message.getBody(), StandardCharsets.UTF_8)));
        } catch (RuntimeException e) {
            // Un message illisible ne doit pas interrompre l'écoute du canal.
            log.warn("Message de statut illisible, ignoré : {}", e.getMessage());
        }
    }
}
