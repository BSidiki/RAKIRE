package com.rakire.graphql;

import com.rakire.domain.monetization.Payment;
import com.rakire.payment.PaymentService;
import com.rakire.payment.PaymentStatusPublisher;
import com.rakire.security.SubscriptionAuthorizer;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.SubscriptionMapping;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Controller;
import reactor.core.publisher.Flux;

import java.util.UUID;

/**
 * Suivi d'un paiement en attente.
 *
 * <p>L'attente est réelle : l'utilisateur doit valider sur son téléphone, puis l'opérateur
 * nous rappelle. Sans cet abonnement, l'application n'aurait d'autre choix que d'interroger
 * le serveur en boucle — coûteux en données sur les réseaux visés.
 *
 * <p><strong>Réservé au payeur</strong> : le flux ne rend que les paiements dont le
 * demandeur est propriétaire, vérifié à chaque émission. Un identifiant de paiement ne
 * suffit donc pas à suivre l'achat de quelqu'un d'autre.
 */
@Controller
public class PaymentSubscriptionController {

    private final PaymentStatusPublisher statuts;
    private final PaymentService paiements;
    private final SubscriptionAuthorizer authorizer;

    public PaymentSubscriptionController(PaymentStatusPublisher statuts, PaymentService paiements,
                                         SubscriptionAuthorizer authorizer) {
        this.statuts = statuts;
        this.paiements = paiements;
        this.authorizer = authorizer;
    }

    @SubscriptionMapping
    public Flux<Payment> paymentStatusChanged(@Argument UUID paymentId,
                                              @AuthenticationPrincipal Jwt jwt) {
        return authorizer.requireUser(jwt)
                .flatMapMany(moi -> statuts.forPayment(paymentId)
                        .mapNotNull(id -> paiements.parId(moi, id)));
    }
}
