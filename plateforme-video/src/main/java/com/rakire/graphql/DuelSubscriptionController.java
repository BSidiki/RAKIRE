package com.rakire.graphql;

import com.rakire.domain.rakire.RakireDuel;
import com.rakire.security.SubscriptionAuthorizer;
import com.rakire.service.DuelScorePublisher;
import com.rakire.service.RakireService;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.SubscriptionMapping;
import org.springframework.stereotype.Controller;
import reactor.core.publisher.Flux;

import java.util.UUID;

/**
 * Scores d'un duel, en direct.
 *
 * <p>Abonnement <strong>public</strong> : un duel est fait pour être regardé, et exiger un
 * compte pour en suivre le score écarterait précisément le public qu'il rassemble.
 * L'appel à {@link SubscriptionAuthorizer#publicAccess()} déclare ce choix explicitement —
 * règle 4.4 : sur WebSocket {@code @PreAuthorize} est inopérant, et
 * {@code SubscriptionAuthorizationRuleTest} fait échouer la construction si un abonnement
 * oublie cet appel.
 *
 * <p>Le flux ne transporte que des identifiants ; l'état courant est rechargé à chaque
 * changement. Sur un duel très suivi, les votes arrivent en rafale et un message porteur du
 * score livrerait une valeur déjà dépassée.
 */
@Controller
public class DuelSubscriptionController {

    private final DuelScorePublisher scores;
    private final RakireService rakire;
    private final SubscriptionAuthorizer authorizer;

    public DuelSubscriptionController(DuelScorePublisher scores, RakireService rakire,
                                      SubscriptionAuthorizer authorizer) {
        this.scores = scores;
        this.rakire = rakire;
        this.authorizer = authorizer;
    }

    @SubscriptionMapping
    public Flux<RakireDuel> duelScoreUpdated(@Argument UUID duelId) {
        authorizer.publicAccess();
        return scores.forDuel(duelId)
                .mapNotNull(rakire::parId);
    }
}
