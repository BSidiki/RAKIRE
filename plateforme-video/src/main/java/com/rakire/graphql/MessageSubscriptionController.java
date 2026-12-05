package com.rakire.graphql;

import com.rakire.domain.messaging.Message;
import com.rakire.security.SubscriptionAuthorizer;
import com.rakire.service.MessagingService;
import org.springframework.graphql.data.method.annotation.SubscriptionMapping;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Controller;
import reactor.core.publisher.Flux;

/**
 * Messages reçus, en direct.
 *
 * <p>Le destinataire est déduit du jeton et jamais d'un argument : sans cela, il suffirait
 * de demander le flux de quelqu'un d'autre pour lire ses conversations privées.
 *
 * <p>Le contrôle d'accès passe par {@link SubscriptionAuthorizer} et non par
 * {@code @PreAuthorize}, inopérant sur WebSocket (règle 4.4, R12).
 */
@Controller
public class MessageSubscriptionController {

    private final MessagingService messagerie;
    private final SubscriptionAuthorizer authorizer;

    public MessageSubscriptionController(MessagingService messagerie,
                                         SubscriptionAuthorizer authorizer) {
        this.messagerie = messagerie;
        this.authorizer = authorizer;
    }

    @SubscriptionMapping
    public Flux<Message> messageReceived(@AuthenticationPrincipal Jwt jwt) {
        return authorizer.requireUser(jwt)
                .flatMapMany(messagerie::flux);
    }
}
