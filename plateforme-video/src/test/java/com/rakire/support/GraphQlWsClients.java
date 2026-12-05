package com.rakire.support;

import org.springframework.graphql.client.WebSocketGraphQlClient;
import org.springframework.graphql.client.WebSocketGraphQlClientInterceptor;
import org.springframework.web.reactive.socket.client.ReactorNettyWebSocketClient;
import reactor.core.publisher.Mono;

import java.util.Map;

/**
 * Clients WebSocket GraphQL pour les tests.
 *
 * <p>Le jeton voyage dans le message {@code connection_init}, pas dans un en-tête HTTP :
 * un navigateur ne peut pas poser d'en-tête {@code Authorization} sur un handshake
 * WebSocket, ce qui est toute la raison d'être de ce mécanisme.
 */
public final class GraphQlWsClients {

    private GraphQlWsClients() {
    }

    /**
     * @param authorization contenu de la clé {@code Authorization} du payload
     *                      ({@code "Bearer <jwt>"}), ou null pour une connexion anonyme
     *                      qui n'envoie aucun payload.
     */
    public static WebSocketGraphQlClient at(int port, String authorization) {
        WebSocketGraphQlClient.Builder<?> builder = WebSocketGraphQlClient.builder(
                "ws://localhost:" + port + "/graphql-ws", new ReactorNettyWebSocketClient());

        if (authorization != null) {
            builder.interceptor(new WebSocketGraphQlClientInterceptor() {
                @Override
                public Mono<Object> connectionInitPayload() {
                    return Mono.just(Map.of("Authorization", authorization));
                }
            });
        }
        return builder.build();
    }

    public static WebSocketGraphQlClient bearer(int port, String accessToken) {
        return at(port, "Bearer " + accessToken);
    }
}
