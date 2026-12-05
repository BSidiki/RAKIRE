package com.rakire.payment;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Abandonne les paiements restés en attente, et rend les places qu'ils retenaient.
 *
 * <p>Un utilisateur qui ferme l'application sans valider sur son téléphone ne prévient
 * personne, et l'opérateur ne rappelle jamais pour dire qu'il ne rappellera pas. Sans ce
 * job, les places réservées par des tentatives abandonnées resteraient bloquées
 * indéfiniment : une salle afficherait complet sans l'être, et l'organisateur perdrait des
 * ventes sans comprendre pourquoi.
 *
 * <p>Le délai est volontairement large. Expirer trop tôt est pire que trop tard : un
 * paiement expiré de notre côté mais confirmé du sien laisserait un acheteur débité sans
 * billet.
 *
 * <p>Le travail transactionnel vit dans {@link PaymentExpirySteps}, un autre bean — écrit
 * ici, il n'obtiendrait pas de transaction.
 */
@Component
public class PaymentExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(PaymentExpiryJob.class);

    private final PaymentExpirySteps etapes;

    public PaymentExpiryJob(PaymentExpirySteps etapes) {
        this.etapes = etapes;
    }

    @Scheduled(fixedDelayString = "PT5M")
    public void abandonnerLesPaiementsOublies() {
        int abandonnes = expirer();
        if (abandonnes > 0) {
            log.info("{} paiement(s) en attente abandonné(s), places rendues", abandonnes);
        }
    }

    /** @return le nombre de paiements abandonnés */
    public int expirer() {
        return etapes.expirer();
    }
}
