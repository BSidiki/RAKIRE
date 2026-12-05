package com.rakire.service;

import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Événements et spectateurs d'un live, dans la mémoire de ce serveur.
 *
 * <p>Correct sur une seule instance. Au-delà, deux choses se cassent : un spectateur de
 * l'instance A ne voit pas le chat relayé par l'instance B, et chaque serveur n'annonce
 * que ses propres spectateurs — le nombre affiché devient faux (R26).
 */
@Component
public class InMemoryLiveActivityPublisher implements LiveActivityPublisher {

    private final Sinks.Many<LiveActivity> sink = Sinks.many().multicast().directBestEffort();

    private final Map<UUID, AtomicInteger> spectateurs = new ConcurrentHashMap<>();

    @Override
    public void publish(LiveActivity activite) {
        sink.tryEmitNext(activite);
    }

    @Override
    public Flux<LiveActivity> forLive(UUID liveId) {
        return sink.asFlux().filter(a -> liveId.equals(a.liveId()));
    }

    @Override
    public int arrivee(UUID liveId) {
        return spectateurs.computeIfAbsent(liveId, k -> new AtomicInteger()).incrementAndGet();
    }

    @Override
    public int depart(UUID liveId) {
        AtomicInteger compteur = spectateurs.get(liveId);
        if (compteur == null) {
            return 0;
        }
        int reste = compteur.decrementAndGet();
        if (reste <= 0) {
            // Libère l'entrée : sans cela, la table garderait une ligne par live passé.
            spectateurs.remove(liveId, compteur);
            return 0;
        }
        return reste;
    }

    @Override
    public int spectateurs(UUID liveId) {
        AtomicInteger compteur = spectateurs.get(liveId);
        return compteur == null ? 0 : Math.max(compteur.get(), 0);
    }
}
