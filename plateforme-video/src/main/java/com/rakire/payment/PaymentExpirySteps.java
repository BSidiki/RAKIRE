package com.rakire.payment;

import com.rakire.domain.enums.PaymentStatus;
import com.rakire.domain.monetization.Payment;
import com.rakire.repository.PaymentRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * L'abandon des paiements oubliés, dans sa propre transaction.
 *
 * <p>Bean séparé de {@link PaymentExpiryJob} pour que le proxy Spring s'applique : appelée
 * depuis sa propre classe, la méthode n'aurait aucune transaction, et les changements
 * d'état ne seraient <strong>jamais écrits</strong> — les places réservées par des
 * tentatives abandonnées resteraient bloquées indéfiniment.
 */
@Component
public class PaymentExpirySteps {

    /** Par passage : borne le travail d'une exécution, le reste attend la suivante. */
    private static final int PAR_PASSAGE = 200;

    private final PaymentRepository payments;
    private final PaymentService paiements;
    private final PaymentProperties properties;
    private final Clock clock;

    public PaymentExpirySteps(PaymentRepository payments, PaymentService paiements,
                              PaymentProperties properties, Clock clock) {
        this.payments = payments;
        this.paiements = paiements;
        this.properties = properties;
        this.clock = clock;
    }

    /** @return le nombre de paiements abandonnés */
    @Transactional
    public int expirer() {
        Instant limite = Instant.now(clock).minus(properties.pendingTtl());
        List<Payment> oublies = payments.enAttenteAvant(PaymentStatus.PENDING, limite,
                PageRequest.of(0, PAR_PASSAGE));

        for (Payment paiement : oublies) {
            paiement.setStatus(PaymentStatus.CANCELLED);
            paiements.rendreLesPlaces(paiement);
        }
        return oublies.size();
    }
}
