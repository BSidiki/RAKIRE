package com.rakire.service;

import reactor.core.publisher.Flux;

import java.util.UUID;

/**
 * Diffusion des changements de statut d'une vidéo (publiée, refusée) vers son auteur.
 *
 * <p>Ne transporte que l'identifiant : l'abonné relit la vidéo en base, comme pour les
 * scores de duel. Deux implémentations, choisies par {@code app.redis.enabled} : en
 * mémoire pour une instance, par Redis Pub/Sub au-delà — le traitement tourne sur une
 * instance, l'auteur peut être connecté à une autre (R26).
 */
public interface VideoStatusPublisher {

    /** Signale que le statut de cette vidéo a changé. À appeler après validation. */
    void publish(UUID videoId);

    /** Flux des changements de statut de cette vidéo. */
    Flux<UUID> forVideo(UUID videoId);
}
