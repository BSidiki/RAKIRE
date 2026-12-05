package com.rakire.redis;

import com.rakire.ratelimit.RateLimiter;
import com.rakire.ratelimit.RedisRateLimiter;
import com.rakire.service.NotificationPublisher;
import com.rakire.service.RedisNotificationPublisher;
import com.rakire.service.RedisSeenVideos;
import com.rakire.service.SeenVideos;
import com.rakire.support.PostgresTestcontainer;
import com.rakire.support.RedisTestcontainer;
import com.rakire.support.TestSecrets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Le câblage conditionnel, avec {@code app.redis.enabled} à vrai.
 *
 * <p>Les autres tests démarrent avec les implémentations en mémoire : sans cette classe,
 * rien ne vérifierait que les versions Redis se construisent réellement. Une condition mal
 * écrite, une dépendance manquante ou une ambiguïté entre deux beans ne se verraient
 * qu'au premier déploiement à plusieurs instances — précisément là où elles coûtent cher.
 */
@SpringBootTest
@Import({PostgresTestcontainer.class, RedisTestcontainer.class})
class RedisWiringTest {

    @DynamicPropertySource
    static void proprietes(DynamicPropertyRegistry registry) {
        TestSecrets.registerWithRedis(registry);
    }

    @Autowired
    RateLimiter limiteur;

    @Autowired
    NotificationPublisher notifications;

    @Autowired
    SeenVideos vues;

    @Test
    @DisplayName("Redis actif : ce sont les implémentations partagées qui sont injectées")
    void cableLesImplementationsRedis() {
        // Les trois cohabitent avec leur version mémoire dans le contexte : c'est
        // @Primary qui tranche, et c'est ce qu'on vérifie ici.
        assertThat(limiteur).isInstanceOf(RedisRateLimiter.class);
        assertThat(notifications).isInstanceOf(RedisNotificationPublisher.class);
        assertThat(vues).isInstanceOf(RedisSeenVideos.class);
    }
}
