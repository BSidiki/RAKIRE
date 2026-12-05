package com.rakire.service;

import com.rakire.redis.RedisFeatures;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/** La mémoire des vidéos vues, contre un vrai Redis. */
class RedisSeenVideosTest {

    private static GenericContainer<?> redis;
    private static LettuceConnectionFactory fabrique;
    private static StringRedisTemplate template;

    @BeforeAll
    static void demarrer() {
        redis = new GenericContainer<>(DockerImageName.parse("redis:7.4-alpine")).withExposedPorts(6379);
        redis.start();
        fabrique = new LettuceConnectionFactory(new RedisStandaloneConfiguration(
                redis.getHost(), redis.getMappedPort(6379)));
        fabrique.afterPropertiesSet();
        template = new StringRedisTemplate(fabrique);
        template.afterPropertiesSet();
    }

    @AfterAll
    static void arreter() {
        if (fabrique != null) {
            fabrique.destroy();
        }
        if (redis != null) {
            redis.stop();
        }
    }

    @Test
    @DisplayName("Ce qui a été marqué est relu")
    void marquerPuisRelire() {
        UUID spectateur = UUID.randomUUID();
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();

        memoire(2000).marquer(spectateur, List.of(a, b));

        assertThat(memoire(2000).dejaVues(spectateur)).containsExactlyInAnyOrder(a, b);
    }

    @Test
    @DisplayName("Seules les plus récentes sont gardées")
    void borneLaMemoire() {
        // Sans cette coupe, un gros consommateur accumulerait des dizaines de milliers
        // d'identifiants pendant toute la durée de rétention.
        UUID spectateur = UUID.randomUUID();
        SeenVideos memoire = memoire(3);

        for (int i = 0; i < 10; i++) {
            memoire.marquer(spectateur, List.of(UUID.randomUUID()));
        }

        assertThat(memoire.dejaVues(spectateur)).hasSize(3);
    }

    @Test
    @DisplayName("La clé porte une expiration")
    void expirationPosee() {
        // C'est ce qui fait de cette mémoire un cache : sans expiration, un spectateur
        // finirait par ne plus rien avoir à voir.
        UUID spectateur = UUID.randomUUID();
        memoire(2000).marquer(spectateur, List.of(UUID.randomUUID()));

        Long resteMs = template.getExpire(
                new RedisFeatures(true, "test").key("vues", spectateur.toString()),
                TimeUnit.MILLISECONDS);

        assertThat(resteMs).isNotNull().isGreaterThan(0);
    }

    @Test
    @DisplayName("Redis injoignable : le fil répète des vidéos, mais répond")
    void panneSansConsequence() {
        LettuceConnectionFactory morte = new LettuceConnectionFactory(
                new RedisStandaloneConfiguration("127.0.0.1", 6399));
        morte.afterPropertiesSet();
        StringRedisTemplate injoignable = new StringRedisTemplate(morte);
        injoignable.afterPropertiesSet();

        SeenVideos memoire = new RedisSeenVideos(injoignable, new RedisFeatures(true, "test"), proprietes(2000));
        UUID spectateur = UUID.randomUUID();

        assertThatCode(() -> memoire.marquer(spectateur, List.of(UUID.randomUUID())))
                .doesNotThrowAnyException();
        assertThat(memoire.dejaVues(spectateur))
                .as("une mémoire indisponible dégrade le fil, elle ne doit pas l'interrompre")
                .isEqualTo(Set.of());

        morte.destroy();
    }

    private static SeenVideos memoire(int maxVues) {
        return new RedisSeenVideos(template, new RedisFeatures(true, "test"), proprietes(maxVues));
    }

    private static FeedProperties proprietes(int maxVues) {
        return new FeedProperties(200, Duration.ofDays(30), Duration.ofMinutes(5), 1.5, 10,
                Duration.ofDays(3), maxVues);
    }
}
