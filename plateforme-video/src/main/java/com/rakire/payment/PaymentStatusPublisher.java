package com.rakire.payment;

import reactor.core.publisher.Flux;

import java.util.UUID;

/**
 * Signale qu'un paiement a changé d'état, pour l'abonnement {@code paymentStatusChanged}.
 *
 * <p>Ne transporte que l'identifiant : l'abonné relit l'état courant en base. Un montant ou
 * un statut recopié dans un message pourrait être dépassé à l'arrivée, et il n'y a aucune
 * raison de faire circuler des informations de paiement sur un canal partagé.
 */
public interface PaymentStatusPublisher {

    void publish(UUID paymentId);

    Flux<UUID> forPayment(UUID paymentId);
}
