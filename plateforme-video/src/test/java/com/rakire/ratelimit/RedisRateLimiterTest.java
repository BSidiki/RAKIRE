package com.rakire.ratelimit;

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

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Le limiteur partagé, contre un vrai Redis.
 *
 * <p>Pas de contexte Spring : une fabrique de connexions suffit, et le test reste rapide.
 * Une doublure ne prouverait rien de ce qui compte ici — l'atomicité du script et
 * l'expiration effective des clés.
 */
class RedisRateLimiterTest {

    private static final RateLimitProperties.Quota TROIS_PAR_HEURE =
            new RateLimitProperties.Quota(3, Duration.ofHours(1));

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

    private RedisRateLimiter limiteur() {
        return new RedisRateLimiter(template, features(), memoire());
    }

    @Test
    @DisplayName("Le quota autorise N appels puis refuse")
    void autorisePuisRefuse() {
        RedisRateLimiter limiteur = limiteur();
        String cle = cleUnique();

        for (int i = 1; i <= 3; i++) {
            assertThat(limiteur.tryConsume(cle, TROIS_PAR_HEURE).allowed()).isTrue();
        }
        assertThat(limiteur.tryConsume(cle, TROIS_PAR_HEURE).allowed()).isFalse();
    }

    @Test
    @DisplayName("Deux instances partagent le même compteur")
    void compteurPartage() {
        // C'est toute la raison d'être de cette implémentation : avec des compteurs
        // locaux, le quota serait multiplié par le nombre de réplicas (R14).
        String cle = cleUnique();
        RedisRateLimiter instanceA = limiteur();
        RedisRateLimiter instanceB = limiteur();

        instanceA.tryConsume(cle, TROIS_PAR_HEURE);
        instanceA.tryConsume(cle, TROIS_PAR_HEURE);
        instanceB.tryConsume(cle, TROIS_PAR_HEURE);

        assertThat(instanceB.tryConsume(cle, TROIS_PAR_HEURE).allowed())
                .as("le quatrième appel doit être refusé, quelle que soit l'instance")
                .isFalse();
    }

    @Test
    @DisplayName("La clé porte une expiration dès le premier appel")
    void expirationPosee() {
        // Sans elle, le compteur ne redescendrait jamais : l'adresse — ou le budget
        // global de SMS — resterait bloquée pour toujours.
        String cle = cleUnique();
        limiteur().tryConsume(cle, new RateLimitProperties.Quota(3, Duration.ofMinutes(30)));

        Long resteMs = template.getExpire(features().key("debit", cle),
                java.util.concurrent.TimeUnit.MILLISECONDS);

        assertThat(resteMs).isNotNull().isGreaterThan(0).isLessThanOrEqualTo(Duration.ofMinutes(30).toMillis());
    }

    @Test
    @DisplayName("La fenêtre repart de zéro une fois expirée")
    void fenetreQuiRepart() throws InterruptedException {
        String cle = cleUnique();
        RateLimitProperties.Quota courte = new RateLimitProperties.Quota(2, Duration.ofMillis(300));
        RedisRateLimiter limiteur = limiteur();

        limiteur.tryConsume(cle, courte);
        limiteur.tryConsume(cle, courte);
        assertThat(limiteur.tryConsume(cle, courte).allowed()).isFalse();

        Thread.sleep(400);

        assertThat(limiteur.tryConsume(cle, courte).allowed())
                .as("la fenêtre écoulée doit rendre le quota")
                .isTrue();
    }

    @Test
    @DisplayName("Redis injoignable : on retombe sur les compteurs locaux, sans tout ouvrir")
    void basculeEnSecours() {
        // Laisser passer pendant une panne ouvrirait la porte à la fraude au SMS
        // surtaxé ; tout refuser empêcherait quiconque de se connecter.
        LettuceConnectionFactory morte = new LettuceConnectionFactory(
                new RedisStandaloneConfiguration("127.0.0.1", 6399));
        morte.afterPropertiesSet();
        StringRedisTemplate injoignable = new StringRedisTemplate(morte);
        injoignable.afterPropertiesSet();

        RedisRateLimiter limiteur = new RedisRateLimiter(injoignable, features(), memoire());
        String cle = cleUnique();

        for (int i = 1; i <= 3; i++) {
            assertThat(limiteur.tryConsume(cle, TROIS_PAR_HEURE).allowed()).isTrue();
        }
        assertThat(limiteur.tryConsume(cle, TROIS_PAR_HEURE).allowed())
                .as("le quota local doit continuer de s'appliquer")
                .isFalse();

        morte.destroy();
    }

    private static String cleUnique() {
        return "ip:" + UUID.randomUUID();
    }

    private static RedisFeatures features() {
        return new RedisFeatures(true, "test");
    }

    private static InMemoryRateLimiter memoire() {
        RateLimitProperties.Quota quota = new RateLimitProperties.Quota(3, Duration.ofHours(1));
        RateLimitProperties proprietes = new RateLimitProperties(true, List.of(), 1000,
                quota, quota, quota, quota, quota,
                new RateLimitProperties.SmsBudget(500, Duration.ofHours(1), 0.8));
        return new InMemoryRateLimiter(proprietes, Clock.systemUTC());
    }
}
