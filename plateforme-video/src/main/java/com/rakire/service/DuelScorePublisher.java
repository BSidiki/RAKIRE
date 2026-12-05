package com.rakire.service;

import reactor.core.publisher.Flux;

import java.util.UUID;

/**
 * Diffusion des scores d'un duel vers les abonnements ouverts.
 *
 * <p>Ne transporte que l'identifiant du duel : l'abonné recharge l'état courant en base.
 * Un duel est regardé par beaucoup de monde en même temps et ses compteurs bougent vite —
 * envoyer l'entité risquerait de livrer un score déjà dépassé, et figerait le schéma JPA
 * dans un format d'échange entre instances.
 *
 * <p>Deux implémentations, choisies par {@code app.redis.enabled}, comme pour les
 * notifications : en mémoire pour une instance, par Redis Pub/Sub au-delà (R26).
 */
public interface DuelScorePublisher {

    /** Signale que le score de ce duel a changé. */
    void publish(UUID duelId);

    /** Flux des changements de score de ce duel. */
    Flux<UUID> forDuel(UUID duelId);
}
