package com.rakire.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Base PostgreSQL réelle pour les tests : le schéma utilise des types ENUM, du JSONB et
 * des tables partitionnées, qui ne se simulent pas fidèlement.
 *
 * <p>Déclarée en bean plutôt qu'en champ {@code @Container} statique : le conteneur suit
 * alors le cycle de vie du contexte Spring, qui est mis en cache et partagé entre les
 * classes de test. Une seule base est démarrée pour toute la suite, à condition que les
 * classes déclarent les mêmes propriétés (voir {@link TestSecrets}).
 */
@TestConfiguration(proxyBeanMethods = false)
public class PostgresTestcontainer {

    @Bean
    @ServiceConnection
    PostgreSQLContainer<?> postgres() {
        return new PostgreSQLContainer<>("postgres:17-alpine");
    }
}
