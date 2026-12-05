package com.rakire.ratelimit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * L'horloge est pilotée par le test : une fenêtre d'une heure se vérifie en quelques
 * millisecondes, et le résultat ne dépend ni de la charge machine ni du hasard.
 */
class InMemoryRateLimiterTest {

    private static final RateLimitProperties.Quota TROIS_PAR_HEURE =
            new RateLimitProperties.Quota(3, Duration.ofHours(1));

    /** Horloge que le test fait avancer à la demande. */
    private static final class HorlogeReglable extends Clock {
        private Instant instant = Instant.parse("2026-09-23T10:00:00Z");

        void avancer(Duration duree) {
            instant = instant.plus(duree);
        }

        @Override public Instant instant() {
            return instant;
        }

        @Override public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override public Clock withZone(java.time.ZoneId zone) {
            return this;
        }
    }

    private final HorlogeReglable horloge = new HorlogeReglable();
    private final InMemoryRateLimiter limiter = new InMemoryRateLimiter(proprietes(1000), horloge);

    @Test
    @DisplayName("Le quota autorise N appels puis refuse")
    void autorisePuisRefuse() {
        for (int i = 1; i <= 3; i++) {
            assertThat(limiter.tryConsume("ip", TROIS_PAR_HEURE).allowed())
                    .as("appel n°%d", i).isTrue();
        }
        assertThat(limiter.tryConsume("ip", TROIS_PAR_HEURE).allowed()).isFalse();
    }

    @Test
    @DisplayName("La fenêtre se rouvre une fois écoulée")
    void rouvreApresLaFenetre() {
        for (int i = 0; i < 3; i++) {
            limiter.tryConsume("ip", TROIS_PAR_HEURE);
        }
        assertThat(limiter.tryConsume("ip", TROIS_PAR_HEURE).allowed()).isFalse();

        horloge.avancer(Duration.ofHours(1));

        assertThat(limiter.tryConsume("ip", TROIS_PAR_HEURE).allowed()).isTrue();
    }

    @Test
    @DisplayName("Le délai d'attente annoncé décroît avec le temps")
    void annonceUnDelaiDAttenteUtile() {
        for (int i = 0; i < 4; i++) {
            limiter.tryConsume("ip", TROIS_PAR_HEURE);
        }
        Duration avant = limiter.tryConsume("ip", TROIS_PAR_HEURE).retryAfter();

        horloge.avancer(Duration.ofMinutes(30));
        Duration apres = limiter.tryConsume("ip", TROIS_PAR_HEURE).retryAfter();

        assertThat(avant).isCloseTo(Duration.ofHours(1), Duration.ofSeconds(1));
        assertThat(apres).isCloseTo(Duration.ofMinutes(30), Duration.ofSeconds(1));
    }

    @Test
    @DisplayName("Deux clés ne se gênent pas")
    void isoleLesCles() {
        for (int i = 0; i < 3; i++) {
            limiter.tryConsume("ip-a", TROIS_PAR_HEURE);
        }
        assertThat(limiter.tryConsume("ip-a", TROIS_PAR_HEURE).allowed()).isFalse();
        assertThat(limiter.tryConsume("ip-b", TROIS_PAR_HEURE).allowed()).isTrue();
    }

    @Test
    @DisplayName("Le compteur permet d'alerter avant d'atteindre la limite")
    void exposeLaFractionConsommee() {
        // C'est ce qui rend possible l'alerte à 80 % du budget SMS.
        limiter.tryConsume("budget", TROIS_PAR_HEURE);
        assertThat(limiter.tryConsume("budget", TROIS_PAR_HEURE).usedFraction())
                .isCloseTo(2.0 / 3, org.assertj.core.data.Offset.offset(0.001));
    }

    @Test
    @DisplayName("Le nombre d'entrées suivies reste borné")
    void borneLaMemoire() {
        // Sans ce plafond, un balayage IPv6 créerait une entrée par requête et la
        // protection deviendrait elle-même le moyen de faire tomber le serveur.
        InMemoryRateLimiter borne = new InMemoryRateLimiter(proprietes(10), horloge);
        for (int i = 0; i < 5000; i++) {
            borne.tryConsume("2001:db8::" + Integer.toHexString(i), TROIS_PAR_HEURE);
        }
        assertThat(borne.trackedKeys()).isLessThanOrEqualTo(10);
    }

    private static RateLimitProperties proprietes(int maxCles) {
        RateLimitProperties.Quota quota = new RateLimitProperties.Quota(3, Duration.ofHours(1));
        return new RateLimitProperties(true, List.of(), maxCles, quota, quota, quota, quota, quota,
                new RateLimitProperties.SmsBudget(500, Duration.ofHours(1), 0.8));
    }
}
