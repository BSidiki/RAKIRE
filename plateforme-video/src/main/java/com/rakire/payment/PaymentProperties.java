package com.rakire.payment;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Réglages des paiements.
 *
 * @param pendingTtl     délai au-delà duquel un paiement resté en attente est abandonné et
 *                       ses places rendues. Volontairement large : expirer trop tôt
 *                       laisserait un acheteur débité par l'opérateur sans rien recevoir
 * @param callbackSecret secret partagé avec l'opérateur, vérifié sur chaque callback.
 *                       <strong>Jamais commité</strong> (règle 4.4) : sans lui, n'importe
 *                       qui sur Internet pourrait déclarer des paiements réussis
 */
@ConfigurationProperties(prefix = "app.payment")
public record PaymentProperties(Duration pendingTtl, String callbackSecret) {

    public PaymentProperties {
        if (pendingTtl == null || pendingTtl.isZero() || pendingTtl.isNegative()) {
            throw new IllegalStateException("app.payment.pending-ttl est obligatoire et doit être positif");
        }
    }

    /** Un callback n'est accepté que si un secret est configuré : sinon, tout serait ouvert. */
    public boolean callbackConfigure() {
        return callbackSecret != null && !callbackSecret.isBlank();
    }
}
