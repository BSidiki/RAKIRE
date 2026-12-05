package com.rakire.service;

import com.rakire.domain.messaging.Message;
import reactor.core.publisher.Flux;

import java.util.UUID;

/**
 * Diffusion des messages vers les abonnements ouverts.
 *
 * <p>Même contrat que {@link NotificationPublisher} : le message doit être enregistré et la
 * transaction validée <strong>avant</strong> l'appel, une autre instance rechargeant la
 * ligne en base pour la distribuer (R26).
 */
public interface MessagePublisher {

    /** Diffuse un message déjà enregistré, à destination de son destinataire. */
    void publish(UUID destinataire, Message message);

    /** Flux des messages reçus par cet utilisateur. */
    Flux<Message> forRecipient(UUID recipientId);
}
