package com.rakire.payment;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Réglages des retraits.
 *
 * @param minAmountXof montant minimum d'un retrait. Chaque versement coûte des frais à la
 *                     plateforme : en dessous d'un certain seuil, le retrait coûterait plus
 *                     qu'il ne rapporte au créateur
 * @param minAge       âge minimum pour retirer. Un paiement sortant engage la
 *                     responsabilité de la plateforme (règle 4.1)
 */
@ConfigurationProperties(prefix = "app.payout")
public record PayoutProperties(long minAmountXof, int minAge) {

    public PayoutProperties {
        if (minAmountXof <= 0) {
            throw new IllegalStateException("app.payout.min-amount-xof doit être positif");
        }
        if (minAge <= 0) {
            throw new IllegalStateException("app.payout.min-age doit être renseigné et positif");
        }
    }
}
