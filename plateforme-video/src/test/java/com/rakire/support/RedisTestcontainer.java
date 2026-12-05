package com.rakire.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Redis réel pour les tests.
 *
 * <p>Une doublure ne prouverait rien de ce qui nous intéresse : l'atomicité d'un script
 * Lua, l'expiration effective d'une clé, la livraison Pub/Sub entre deux connexions.
 *
 * <p>Les classes qui l'importent doivent aussi activer {@code app.redis.enabled} — voir
 * {@link TestSecrets#withRedis}. Sans quoi le contexte démarre les implémentations en
 * mémoire et le conteneur ne sert à rien.
 */
@TestConfiguration(proxyBeanMethods = false)
public class RedisTestcontainer {

    @Bean
    @ServiceConnection(name = "redis")
    GenericContainer<?> redis() {
        return new GenericContainer<>(DockerImageName.parse("redis:7.4-alpine")).withExposedPorts(6379);
    }
}
