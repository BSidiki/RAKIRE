package com.rakire.graphql;

import com.rakire.ratelimit.ClientIpResolver;
import org.springframework.graphql.server.WebGraphQlInterceptor;
import org.springframework.graphql.server.WebGraphQlRequest;
import org.springframework.graphql.server.WebGraphQlResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.Map;

/**
 * Copie dans le contexte GraphQL les informations de transport dont les contrôleurs ont
 * besoin — User-Agent et adresse du client —, lisibles ensuite via {@code @ContextValue}.
 *
 * <p>L'adresse est résolue par {@link ClientIpResolver}, qui n'accorde sa confiance à
 * {@code X-Forwarded-For} que derrière un proxy déclaré.
 */
@Component
public class RequestContextInterceptor implements WebGraphQlInterceptor {

    public static final String USER_AGENT = "userAgent";
    public static final String CLIENT_IP = "clientIp";

    private final ClientIpResolver clientIpResolver;

    public RequestContextInterceptor(ClientIpResolver clientIpResolver) {
        this.clientIpResolver = clientIpResolver;
    }

    @Override
    public Mono<WebGraphQlResponse> intercept(WebGraphQlRequest request, Chain chain) {
        Map<String, Object> context = new HashMap<>();

        String userAgent = request.getHeaders().getFirst(HttpHeaders.USER_AGENT);
        if (userAgent != null) {
            context.put(USER_AGENT, userAgent.length() > 255 ? userAgent.substring(0, 255) : userAgent);
        }

        String clientIp = clientIpResolver.resolve(request.getRemoteAddress(), request.getHeaders());
        if (clientIp != null) {
            context.put(CLIENT_IP, clientIp);
        }

        if (!context.isEmpty()) {
            request.configureExecutionInput((input, builder) ->
                    builder.graphQLContext(context).build());
        }
        return chain.next(request);
    }
}
