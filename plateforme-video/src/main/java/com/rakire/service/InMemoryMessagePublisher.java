package com.rakire.service;

import com.rakire.domain.messaging.Message;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Diffusion des messages dans la mémoire de ce serveur.
 *
 * <p>Correcte sur une seule instance ; au-delà, un destinataire connecté ailleurs ne verrait
 * rien arriver (R26). {@link RedisMessagePublisher} prend alors le relais et s'appuie sur
 * cette classe pour la distribution locale.
 *
 * <p>Un message émis alors que le destinataire n'est pas connecté est simplement perdu ici :
 * il reste en base, et c'est la requête {@code messages} qui le lui montrera.
 */
@Component
public class InMemoryMessagePublisher implements MessagePublisher {

    /** Le destinataire voyage avec le message : l'entité, elle, ne le porte pas. */
    private record Livraison(UUID destinataire, Message message) {}

    private final Sinks.Many<Livraison> sink = Sinks.many().multicast().directBestEffort();

    /** Abonnements ouverts par destinataire, pour éviter des lectures inutiles en base. */
    private final Map<UUID, AtomicInteger> abonnes = new ConcurrentHashMap<>();

    @Override
    public void publish(UUID destinataire, Message message) {
        sink.tryEmitNext(new Livraison(destinataire, message));
    }

    @Override
    public Flux<Message> forRecipient(UUID recipientId) {
        return sink.asFlux()
                .filter(l -> recipientId.equals(l.destinataire()))
                .map(Livraison::message)
                .doOnSubscribe(s -> abonnes
                        .computeIfAbsent(recipientId, k -> new AtomicInteger())
                        .incrementAndGet())
                .doFinally(fin -> abonnes.computeIfPresent(recipientId,
                        (k, compte) -> compte.decrementAndGet() <= 0 ? null : compte));
    }

    /** Un abonnement est-il ouvert sur cette instance pour ce destinataire ? */
    public boolean aUnAbonne(UUID recipientId) {
        return abonnes.containsKey(recipientId);
    }
}
