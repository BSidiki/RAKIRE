package com.rakire.service;

import com.rakire.domain.notification.Notification;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Diffusion des notifications dans la mémoire de ce serveur.
 *
 * <p><strong>Correct sur une seule instance.</strong> Un utilisateur abonné sur l'instance A
 * ne recevra pas une notification publiée par l'instance B (R26). Dès deux réplicas, c'est
 * {@link RedisNotificationPublisher} qui prend le relais — il s'appuie d'ailleurs sur cette
 * classe pour la distribution locale, une fois le message reçu de Redis.
 *
 * <p>Une notification émise alors que personne n'est abonné est simplement perdue : c'est
 * le comportement voulu, la remise hors-ligne étant assurée par les notifications push et
 * par la requête {@code notifications}.
 */
@Component
public class InMemoryNotificationPublisher implements NotificationPublisher {

    /**
     * directBestEffort : un abonné lent perd des messages plutôt que de bloquer les autres,
     * et le flux survit au départ du dernier abonné.
     */
    private final Sinks.Many<Notification> sink = Sinks.many().multicast().directBestEffort();

    /**
     * Nombre d'abonnements ouverts par destinataire, sur cette instance.
     *
     * <p>Permet à {@link RedisNotificationPublisher} de ne recharger une notification en
     * base que si quelqu'un l'attend ici. Sans ce filtre, chaque instance ferait une
     * requête pour chaque notification de la plateforme, alors qu'une seule est concernée.
     *
     * <p>Une entrée disparaît dès que son dernier abonnement se ferme : la table suit le
     * nombre de connexions ouvertes, pas le nombre d'utilisateurs inscrits.
     */
    private final Map<UUID, AtomicInteger> abonnes = new ConcurrentHashMap<>();

    @Override
    public void publish(Notification notification) {
        sink.tryEmitNext(notification);
    }

    @Override
    public Flux<Notification> forRecipient(UUID recipientId) {
        return sink.asFlux()
                .filter(n -> recipientId.equals(n.getRecipientId()))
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
