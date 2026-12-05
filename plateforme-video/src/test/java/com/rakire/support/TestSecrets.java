package com.rakire.support;

import org.springframework.test.context.DynamicPropertyRegistry;

import java.security.SecureRandom;
import java.util.Base64;

/**
 * Secrets d'authentification propres aux tests, générés à chaque exécution : aucune valeur
 * sensible n'est écrite dans le dépôt, conformément à la règle 4.4 du CLAUDE.md.
 *
 * <p>Les valeurs sont constantes pour toute la JVM de test : les classes qui les déclarent
 * partagent donc le même contexte Spring, et par conséquent le même conteneur PostgreSQL.
 */
public final class TestSecrets {

    private static final SecureRandom RANDOM = new SecureRandom();

    public static final String JWT_SECRET = randomKey();
    public static final String OTP_PEPPER = randomKey();

    private TestSecrets() {
    }

    /** À appeler depuis un {@code @DynamicPropertySource}. */
    public static void register(DynamicPropertyRegistry registry) {
        registry.add("app.auth.jwt-secret", () -> JWT_SECRET);
        registry.add("app.auth.otp-pepper", () -> OTP_PEPPER);
    }

    /**
     * Comme {@link #register}, en activant en plus les implémentations Redis.
     *
     * <p>À utiliser avec {@link RedisTestcontainer}. Les classes qui l'appellent forment
     * un second contexte Spring, distinct de celui des autres tests : c'est voulu, les
     * deux câblages doivent être vérifiés.
     */
    public static void registerWithRedis(DynamicPropertyRegistry registry) {
        register(registry);
        registry.add("app.redis.enabled", () -> true);
    }

    /** Clé de 32 octets encodée en Base64, au format attendu par la configuration. */
    public static String randomKey() {
        byte[] key = new byte[32];
        RANDOM.nextBytes(key);
        return Base64.getEncoder().encodeToString(key);
    }
}
