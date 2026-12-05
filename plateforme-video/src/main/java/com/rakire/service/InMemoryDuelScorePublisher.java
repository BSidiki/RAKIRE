package com.rakire.service;

import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

import java.util.UUID;

/**
 * Diffusion des scores dans la mémoire de ce serveur.
 *
 * <p>Correcte sur une seule instance. Au-delà, un spectateur connecté à l'instance A ne
 * verrait pas les votes comptés par l'instance B : le score semblerait figé (R26). C'est
 * alors {@link RedisDuelScorePublisher} qui prend le relais, en s'appuyant sur cette classe
 * pour la distribution locale.
 */
@Component
public class InMemoryDuelScorePublisher implements DuelScorePublisher {

    /**
     * directBestEffort : un abonné lent perd des mises à jour plutôt que de retenir les
     * autres. C'est sans conséquence ici — chaque message dit seulement « ce duel a
     * changé », et l'abonné recharge l'état courant.
     */
    private final Sinks.Many<UUID> sink = Sinks.many().multicast().directBestEffort();

    @Override
    public void publish(UUID duelId) {
        sink.tryEmitNext(duelId);
    }

    @Override
    public Flux<UUID> forDuel(UUID duelId) {
        return sink.asFlux().filter(duelId::equals);
    }
}
