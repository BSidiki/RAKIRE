package com.rakire.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;

import java.time.Clock;

/**
 * Horloge injectable.
 *
 * <p>Permet de tester les fenêtres de temps en avançant l'horloge plutôt qu'en dormant :
 * un test de quota horaire reste instantané et déterministe. En UTC, comme la base.
 */
@Configuration
public class ClockConfig {

    @Bean
    @ConditionalOnMissingBean
    Clock clock() {
        return Clock.systemUTC();
    }
}
