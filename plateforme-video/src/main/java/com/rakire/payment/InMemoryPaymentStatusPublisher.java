package com.rakire.payment;

import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

import java.util.UUID;

/**
 * Diffusion des changements d'état dans la mémoire de ce serveur.
 *
 * <p>Correcte sur une seule instance. Au-delà, le callback de l'opérateur atterrit sur
 * l'instance que choisit le répartiteur, alors que l'acheteur attend sur une autre : son
 * écran resterait sur « en attente » jusqu'au bout (R26). D'où
 * {@link RedisPaymentStatusPublisher} dès deux réplicas.
 */
@Component
public class InMemoryPaymentStatusPublisher implements PaymentStatusPublisher {

    private final Sinks.Many<UUID> sink = Sinks.many().multicast().directBestEffort();

    @Override
    public void publish(UUID paymentId) {
        sink.tryEmitNext(paymentId);
    }

    @Override
    public Flux<UUID> forPayment(UUID paymentId) {
        return sink.asFlux().filter(paymentId::equals);
    }
}
