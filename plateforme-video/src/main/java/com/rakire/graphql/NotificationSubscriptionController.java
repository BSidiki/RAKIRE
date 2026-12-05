package com.rakire.graphql;

import com.rakire.domain.notification.Notification;
import com.rakire.security.SubscriptionAuthorizer;
import com.rakire.service.NotificationPublisher;
import org.springframework.graphql.data.method.annotation.SubscriptionMapping;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Controller;
import reactor.core.publisher.Flux;

/**
 * Abonnement aux notifications de l'utilisateur connecté.
 *
 * <p>Le jeton est validé à l'ouverture de la connexion WebSocket, dans le message
 * connection_init (voir {@code GraphQlWebSocketSecurityConfig}), puis le droit d'accès est
 * contrôlé ici par {@link SubscriptionAuthorizer} — obligatoire pour tout abonnement.
 *
 * <p>Le filtrage par destinataire se fait côté serveur : aucun argument ne permet de
 * s'abonner aux notifications de quelqu'un d'autre.
 */
@Controller
public class NotificationSubscriptionController {

    private final NotificationPublisher publisher;
    private final SubscriptionAuthorizer authorizer;

    public NotificationSubscriptionController(NotificationPublisher publisher,
                                              SubscriptionAuthorizer authorizer) {
        this.publisher = publisher;
        this.authorizer = authorizer;
    }

    @SubscriptionMapping
    public Flux<Notification> notificationReceived(@AuthenticationPrincipal Jwt jwt) {
        return authorizer.requireUser(jwt)
                .flatMapMany(publisher::forRecipient);
    }
}
