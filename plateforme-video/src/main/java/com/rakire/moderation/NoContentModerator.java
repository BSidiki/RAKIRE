package com.rakire.moderation;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Bean;

import java.util.Optional;

/**
 * Aucun analyseur configuré : la file n'est pas pré-triée.
 *
 * <p>Ce n'est pas une dégradation de la modération, seulement de son confort. Tous les
 * signalements restent dans la file, dans l'ordre de priorité prévu par la règle 4.6, et
 * les modérateurs tranchent comme d'habitude.
 */
@Configuration
public class NoContentModerator {

    @Bean
    @ConditionalOnMissingBean(ContentModerator.class)
    ContentModerator aucunAnalyseur() {
        return texte -> Optional.empty();
    }
}
