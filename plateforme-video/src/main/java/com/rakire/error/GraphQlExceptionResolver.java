package com.rakire.error;

import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.schema.DataFetchingEnvironment;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.graphql.execution.DataFetcherExceptionResolverAdapter;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * Traduit les exceptions en erreurs GraphQL. Toute exception non reconnue ici devient
 * une erreur INTERNAL_ERROR générique, sans détail technique exposé au client.
 * (Les refus d'accès Spring Security sont gérés par le résolveur fourni par Spring GraphQL.)
 */
@Component
public class GraphQlExceptionResolver extends DataFetcherExceptionResolverAdapter {

    private static final Logger log = LoggerFactory.getLogger(GraphQlExceptionResolver.class);

    @Override
    protected GraphQLError resolveToSingleError(Throwable ex, DataFetchingEnvironment env) {
        if (ex instanceof ApiException api) {
            Map<String, Object> extensions = new HashMap<>(api.getDetails());
            extensions.put("code", api.getCode().name());
            return GraphqlErrorBuilder.newError(env)
                    .errorType(api.getCode().errorType())
                    .message(api.getMessage())
                    .extensions(extensions)
                    .build();
        }
        // Règles métier des entités (solde insuffisant, statut de duel incorrect...)
        if (ex instanceof IllegalArgumentException || ex instanceof IllegalStateException) {
            return GraphqlErrorBuilder.newError(env)
                    .errorType(ErrorType.BAD_REQUEST)
                    .message(ex.getMessage())
                    .extensions(Map.of("code", ErrorCode.VALIDATION.name()))
                    .build();
        }
        // Le client ne recevra qu'un INTERNAL_ERROR générique : sans cette trace, une panne
        // serveur serait invisible aussi bien côté client que dans les journaux.
        log.error("Exception non gérée sur le champ GraphQL {}", path(env), ex);
        return null;
    }

    private static String path(DataFetchingEnvironment env) {
        return env == null || env.getExecutionStepInfo() == null
                ? "(inconnu)"
                : env.getExecutionStepInfo().getPath().toString();
    }
}
