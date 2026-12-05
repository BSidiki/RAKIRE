package com.rakire.service;

import com.rakire.domain.messaging.Message;
import com.rakire.redis.RedisFeatures;
import com.rakire.repository.MessageRepository;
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
 * Diffusion des messages à travers toutes les instances, par Redis Pub/Sub.
 *
 * <p>Le message transporte l'identifiant du message et celui du destinataire, rien de plus.
 * Sérialiser le contenu le ferait transiter en clair par un canal partagé, alors qu'une
 * conversation privée n'a aucune raison d'y circuler : l'instance concernée relit la ligne
 * en base, comme pour les notifications.
 */
@Component
@Primary
@ConditionalOnProperty(prefix = "app.redis", name = "enabled", havingValue = "true")
public class RedisMessagePublisher implements MessagePublisher, MessageListener {

    private static final Logger log = LoggerFactory.getLogger(RedisMessagePublisher.class);

    private static final String CANAL = "messages";

    private final StringRedisTemplate redis;
    private final MessageRepository messages;
    private final InMemoryMessagePublisher local;
    private final String canal;

    public RedisMessagePublisher(StringRedisTemplate redis, RedisFeatures features,
                                 MessageRepository messages, InMemoryMessagePublisher local,
                                 RedisMessageListenerContainer ecoute) {
        this.redis = redis;
        this.messages = messages;
        this.local = local;
        this.canal = features.channel(CANAL);
        ecoute.addMessageListener(this, new ChannelTopic(this.canal));
    }

    @Override
    public void publish(UUID destinataire, Message message) {
        try {
            redis.convertAndSend(canal, message.getId() + ":" + destinataire);
        } catch (RuntimeException e) {
            log.warn("Message non diffusé, distribution locale seulement : {}", e.getMessage());
            local.publish(destinataire, message);
        }
    }

    @Override
    public Flux<Message> forRecipient(UUID recipientId) {
        return local.forRecipient(recipientId);
    }

    @Override
    public void onMessage(org.springframework.data.redis.connection.Message message, byte[] motif) {
        String contenu = new String(message.getBody(), StandardCharsets.UTF_8);
        int separateur = contenu.indexOf(':');
        if (separateur <= 0) {
            log.warn("Message de conversation illisible, ignoré");
            return;
        }
        try {
            UUID destinataire = UUID.fromString(contenu.substring(separateur + 1));
            if (!local.aUnAbonne(destinataire)) {
                return;   // personne ici : inutile d'interroger la base
            }
            UUID messageId = UUID.fromString(contenu.substring(0, separateur));
            messages.findById(messageId).ifPresent(m -> local.publish(destinataire, m));
        } catch (RuntimeException e) {
            // Ni un message malformé ni une base indisponible ne doivent arrêter l'écoute.
            log.warn("Message non distribué : {}", e.getMessage());
        }
    }
}
