package com.rakire.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
import org.springframework.security.access.hierarchicalroles.RoleHierarchyImpl;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

/**
 * L'endpoint GraphQL est ouvert au niveau HTTP car certaines opérations sont publiques
 * (requestOtp, fil public...). Le contrôle d'accès se fait opération par opération,
 * avec @PreAuthorize sur les contrôleurs GraphQL.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http,
                                            JwtAuthenticationConverter jwtAuthenticationConverter) throws Exception {
        http
                .csrf(csrf -> csrf.disable())   // API sans cookies : jetons Bearer uniquement
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // Le handshake WebSocket est ouvert : l'authentification a lieu dans
                        // le message connection_init, pas au niveau HTTP (voir GraphQlWebSocketSecurityConfig).
                        .requestMatchers("/graphql", "/graphql-ws", "/graphiql", "/graphiql/**", "/error").permitAll()
                        // Rappel de l'opérateur Mobile Money : il n'a pas de compte et ne
                        // porte donc aucun JWT. Sa protection est le secret partagé, vérifié
                        // dans PaymentCallbackController — ouvert ici, jamais sans secret là-bas.
                        .requestMatchers("/api/payments/callback", "/api/payments/payouts/callback").permitAll()
                        // Appels du serveur de diffusion, protégés par leur secret partagé.
                        .requestMatchers("/api/live/hooks/**").permitAll()
                        .anyRequest().denyAll())
                .oauth2ResourceServer(o -> o.jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter)));
        return http.build();
    }

    /**
     * Le claim "roles" du JWT devient les autorités ROLE_USER, ROLE_CREATOR...
     * Exposé en bean : le chemin HTTP et le chemin WebSocket doivent produire exactement
     * les mêmes autorités, sinon les @PreAuthorize se comporteraient différemment
     * selon le transport.
     */
    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName("roles");
        authorities.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return converter;
    }

    /** Un ADMIN a tous les droits d'un MODERATOR, qui a ceux d'un CREATOR, etc. */
    @Bean
    static RoleHierarchy roleHierarchy() {
        return RoleHierarchyImpl.fromHierarchy("""
                ROLE_ADMIN > ROLE_MODERATOR
                ROLE_MODERATOR > ROLE_CREATOR
                ROLE_CREATOR > ROLE_USER
                """);
    }
}
