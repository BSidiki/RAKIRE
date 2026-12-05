package com.rakire.service;

import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

import java.util.UUID;

/**
 * Diffusion des statuts vidéo dans la mémoire de ce serveur.
 *
 * <p>Correcte sur une seule instance ; au-delà, {@link RedisVideoStatusPublisher} prend le
 * relais en s'appuyant sur cette classe pour la distribution locale.
 */
@Component
public class InMemoryVideoStatusPublisher implements VideoStatusPublisher {

    /**
     * directBestEffort : un abonné lent ne retient pas les autres. Sans conséquence — le
     * message dit seulement « cette vidéo a changé », et l'abonnement relit l'état.
     */
    private final Sinks.Many<UUID> sink = Sinks.many().multicast().directBestEffort();

    @Override
    public void publish(UUID videoId) {
        sink.tryEmitNext(videoId);
    }

    @Override
    public Flux<UUID> forVideo(UUID videoId) {
        return sink.asFlux().filter(videoId::equals);
    }
}
