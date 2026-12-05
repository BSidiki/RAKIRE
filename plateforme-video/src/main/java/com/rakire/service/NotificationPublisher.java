package com.rakire.service;

import com.rakire.domain.notification.Notification;
import reactor.core.publisher.Flux;

import java.util.UUID;

/**
 * Diffusion des notifications vers les abonnements WebSocket ouverts.
 *
 * <p>Deux implémentations : {@link InMemoryNotificationPublisher}, correcte sur une seule
 * instance, et {@link RedisNotificationPublisher}, qui traverse les instances. Le choix se
 * fait par {@code app.redis.enabled} ; le code appelant ne sait pas laquelle il utilise.
 *
 * <p><strong>La notification doit être enregistrée et la transaction validée avant
 * l'appel</strong> : une autre instance recharge la ligne en base pour la distribuer, et
 * ne la trouverait pas si elle n'était pas encore visible.
 */
public interface NotificationPublisher {

    /** Diffuse une notification déjà enregistrée en base. */
    void publish(Notification notification);

    /** Flux des notifications destinées à cet utilisateur, et à lui seul. */
    Flux<Notification> forRecipient(UUID recipientId);
}
