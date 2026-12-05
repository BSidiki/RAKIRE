package com.rakire.security;

import org.springframework.graphql.server.support.AbstractAuthenticationWebSocketInterceptor;
import org.springframework.graphql.server.support.AuthenticationExtractor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import reactor.core.publisher.Mono;
import reactor.util.context.Context;
import reactor.util.context.ContextView;

/**
 * Authentifie la connexion WebSocket à partir du jeton transmis dans {@code connection_init}.
 *
 * <p>Reprend le comportement de {@code AuthenticationWebSocketInterceptor} de Spring GraphQL
 * 1.4.0, <strong>en corrigeant un défaut</strong> : cette classe (qui est {@code final},
 * d'où cette réécriture plutôt qu'une sous-classe) écrit le contexte de sécurité sans
 * vérifier qu'il existe. Sur une connexion anonyme, aucun contexte n'a été mémorisé et
 * l'appel devient {@code Context.of(clé, null)}, qui lève un
 * {@code NullPointerException: value} ; la session est alors fermée avec le code 1011 dès
 * la première opération.
 *
 * <p>Conséquence sans ce correctif : <strong>toute connexion anonyme est inutilisable</strong>,
 * ce qui condamnerait les abonnements publics prévus au schéma, comme {@code liveActivity}.
 * Voir R13 dans docs/RISQUES.md.
 *
 * <p>Ici, une connexion anonyme n'écrit simplement aucun contexte : la connexion reste
 * ouverte, et c'est {@code SubscriptionAuthorizer} qui refuse les abonnements privés, avec
 * un code d'erreur exploitable par le client.
 */
public class GraphQlWebSocketAuthenticationInterceptor extends AbstractAuthenticationWebSocketInterceptor {

    /** Clé attendue par SecurityContextThreadLocalAccessor, identique à celle de Spring GraphQL. */
    private static final String SECURITY_CONTEXT_KEY = SecurityContext.class.getName();

    private final AuthenticationManager authenticationManager;

    public GraphQlWebSocketAuthenticationInterceptor(AuthenticationExtractor extractor,
                                                     AuthenticationManager authenticationManager) {
        super(extractor);
        this.authenticationManager = authenticationManager;
    }

    @Override
    protected Mono<Authentication> authenticate(Authentication authentication) {
        return Mono.just(this.authenticationManager.authenticate(authentication));
    }

    @Override
    protected ContextView getContextToWrite(SecurityContext securityContext) {
        if (securityContext == null || securityContext.getAuthentication() == null) {
            return Context.empty();
        }
        return Context.of(SECURITY_CONTEXT_KEY, securityContext);
    }
}
