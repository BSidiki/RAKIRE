package com.rakire.graphql;

import com.rakire.security.SubscriptionAuthorizer;
import com.rakire.service.LiveActivity;
import com.rakire.service.LiveService;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.SubscriptionMapping;
import org.springframework.stereotype.Controller;
import reactor.core.publisher.Flux;

import java.util.UUID;

/**
 * Chat et spectateurs d'un direct.
 *
 * <p>Abonnement <strong>public</strong> : un direct se regarde sans compte, et exiger une
 * connexion pour le suivre écarterait la majeure partie du public. Écrire dans le chat,
 * en revanche, demande un compte — c'est une mutation.
 *
 * <p>L'appel à {@link SubscriptionAuthorizer#publicAccess()} déclare ce choix
 * explicitement, comme l'impose la règle 4.4.
 */
@Controller
public class LiveSubscriptionController {

    private final LiveService lives;
    private final SubscriptionAuthorizer authorizer;

    public LiveSubscriptionController(LiveService lives, SubscriptionAuthorizer authorizer) {
        this.lives = lives;
        this.authorizer = authorizer;
    }

    @SubscriptionMapping
    public Flux<LiveActivity> liveActivity(@Argument UUID liveId) {
        authorizer.publicAccess();
        return lives.flux(liveId);
    }
}
