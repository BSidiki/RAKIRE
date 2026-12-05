package com.rakire.error;

import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.graphql.execution.SubscriptionExceptionResolverAdapter;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * Traduit les exceptions émises par un flux d'abonnement.
 *
 * <p>Spring GraphQL n'applique pas les {@code DataFetcherExceptionResolver} aux erreurs
 * signalées par le {@code Publisher} d'un abonnement : sans ce résolveur, le client reçoit
 * un {@code INTERNAL_ERROR} sans code exploitable et <strong>rien n'est journalisé côté
 * serveur</strong>. Un abonnement qui tombe en panne serait donc invisible.
 *
 * <p>Comme pour les requêtes, aucun détail technique n'est renvoyé au client.
 */
@Component
public class GraphQlSubscriptionExceptionResolver extends SubscriptionExceptionResolverAdapter {

    private static final Logger log = LoggerFactory.getLogger(GraphQlSubscriptionExceptionResolver.class);

    @Override
    protected GraphQLError resolveToSingleError(Throwable ex) {
        if (ex instanceof ApiException api) {
            Map<String, Object> extensions = new HashMap<>(api.getDetails());
            extensions.put("code", api.getCode().name());
            return GraphqlErrorBuilder.newError()
                    .errorType(api.getCode().errorType())
                    .message(api.getMessage())
                    .extensions(extensions)
                    .build();
        }

        log.error("Abonnement interrompu par une exception non gérée", ex);
        return GraphqlErrorBuilder.newError()
                .errorType(org.springframework.graphql.execution.ErrorType.INTERNAL_ERROR)
                .message("L'abonnement a été interrompu, reconnectez-vous")
                .extensions(Map.of("code", ErrorCode.SUBSCRIPTION_FAILED.name()))
                .build();
    }
}
