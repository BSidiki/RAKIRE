package com.rakire.security;

import com.rakire.repository.UserRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.graphql.server.support.BearerTokenAuthenticationExtractor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationProvider;

/**
 * Authentification des abonnements GraphQL sur WebSocket.
 *
 * <p>Un navigateur ne peut pas poser d'en-tête {@code Authorization} sur une connexion
 * WebSocket : le protocole graphql-transport-ws prévoit donc de transmettre le jeton dans
 * le message {@code connection_init}, sous la forme
 * <pre>{"type":"connection_init","payload":{"Authorization":"Bearer &lt;jwt&gt;"}}</pre>
 *
 * <p>Le jeton est validé une fois, à l'ouverture ; le contexte de sécurité obtenu vaut
 * ensuite pour toute la durée de la session, et les {@code @PreAuthorize} des contrôleurs
 * s'appliquent aux abonnements comme aux requêtes HTTP.
 *
 * <p>Jeton absent, malformé, expiré ou compte inactif : la connexion est fermée avec le
 * code {@code 4401 Unauthorized} et aucun abonnement n'est possible. L'application mobile
 * doit alors rafraîchir son jeton et rouvrir la connexion.
 */
@Configuration
public class GraphQlWebSocketSecurityConfig {

    /**
     * Un seul {@code WebSocketGraphQlInterceptor} est consulté pour le cycle de vie de la
     * connexion : la vérification du statut du compte est donc portée par le gestionnaire
     * d'authentification, et non par un second intercepteur qui serait ignoré.
     */
    @Bean
    GraphQlWebSocketAuthenticationInterceptor graphQlWebSocketAuthentication(JwtDecoder jwtDecoder,
                                                                            JwtAuthenticationConverter converter,
                                                                            UserRepository users) {
        JwtAuthenticationProvider provider = new JwtAuthenticationProvider(jwtDecoder);
        provider.setJwtAuthenticationConverter(converter);

        AuthenticationManager manager =
                new ActiveAccountAuthenticationManager(new ProviderManager(provider), users);

        return new GraphQlWebSocketAuthenticationInterceptor(new BearerTokenAuthenticationExtractor(), manager);
    }
}
