package com.rakire.payment;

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
 * Diffusion des changements d'état à travers toutes les instances.
 *
 * <p>Indispensable ici plus qu'ailleurs : le callback de l'opérateur arrive sur l'instance
 * que désigne le répartiteur de charge, sans aucun rapport avec celle où l'acheteur attend
 * sa confirmation. Sans partage, il verrait « en attente » alors que son argent est parti
 * et ses pièces créditées.
 */
@Component
@Primary
@ConditionalOnProperty(prefix = "app.redis", name = "enabled", havingValue = "true")
public class RedisPaymentStatusPublisher implements PaymentStatusPublisher, MessageListener {

    private static final Logger log = LoggerFactory.getLogger(RedisPaymentStatusPublisher.class);

    private static final String CANAL = "paiements";

    private final StringRedisTemplate redis;
    private final InMemoryPaymentStatusPublisher local;
    private final String canal;

    public RedisPaymentStatusPublisher(StringRedisTemplate redis, RedisFeatures features,
                                       InMemoryPaymentStatusPublisher local,
                                       RedisMessageListenerContainer ecoute) {
        this.redis = redis;
        this.local = local;
        this.canal = features.channel(CANAL);
        ecoute.addMessageListener(this, new ChannelTopic(this.canal));
    }

    @Override
    public void publish(UUID paymentId) {
        try {
            redis.convertAndSend(canal, paymentId.toString());
        } catch (RuntimeException e) {
            // Le paiement est déjà enregistré : la diffusion n'est qu'un confort d'affichage.
            log.warn("Changement d'état non diffusé, distribution locale seulement : {}",
                    e.getMessage());
            local.publish(paymentId);
        }
    }

    @Override
    public Flux<UUID> forPayment(UUID paymentId) {
        return local.forPayment(paymentId);
    }

    @Override
    public void onMessage(org.springframework.data.redis.connection.Message message, byte[] motif) {
        try {
            local.publish(UUID.fromString(new String(message.getBody(), StandardCharsets.UTF_8)));
        } catch (RuntimeException e) {
            log.warn("Message de paiement illisible, ignoré : {}", e.getMessage());
        }
    }
}
