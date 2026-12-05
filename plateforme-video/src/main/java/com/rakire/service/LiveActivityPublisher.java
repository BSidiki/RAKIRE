package com.rakire.service;

import reactor.core.publisher.Flux;

import java.util.UUID;

/**
 * Diffusion des événements d'un live, et comptage des spectateurs.
 *
 * <p>Deux implémentations, choisies par {@code app.redis.enabled}. Sans Redis, le comptage
 * des spectateurs est <strong>local à l'instance</strong> : chaque serveur annonce les
 * siens, et le nombre affiché est faux dès qu'il y en a plusieurs (R26).
 */
public interface LiveActivityPublisher {

    /** Diffuse un événement à tous les spectateurs de ce live. */
    void publish(LiveActivity activite);

    /** Flux des événements de ce live. */
    Flux<LiveActivity> forLive(UUID liveId);

    /** Un spectateur de plus ; renvoie le nouveau total. */
    int arrivee(UUID liveId);

    /** Un spectateur de moins ; renvoie le nouveau total. */
    int depart(UUID liveId);

    /** Nombre de spectateurs actuellement connectés. */
    int spectateurs(UUID liveId);
}
