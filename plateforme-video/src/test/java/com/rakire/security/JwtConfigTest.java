package com.rakire.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Les contrôles au démarrage sur les secrets.
 *
 * <p>Aucun contexte Spring : ce qui se vérifie ici est le <strong>message</strong> obtenu
 * quand la configuration est mal chargée. C'est le seul moment où quelqu'un le lira, et il
 * doit dire quoi faire.
 */
class JwtConfigTest {

    /** 44 caractères de Base64, soit 32 octets : la forme attendue. */
    private static final String SECRET = "aG9yc2ViYXR0ZXJ5c3RhcGxlaG9yc2ViYXR0ZXJ5c3Q=";

    private final JwtConfig config = new JwtConfig();

    @Test
    @DisplayName("Un secret non résolu nomme le profil manquant, pas le Base64")
    void placeholderNonResolu() {
        // Lancé sans le profil dev, la valeur reste la chaîne ${JWT_SECRET} : le décodeur
        // butait sur son « $ » et sortait « Illegal base64 character 24 », qui envoie
        // chercher un secret corrompu alors qu'il n'est simplement pas chargé.
        assertThatThrownBy(() -> config.jwtSigningKey(proprietes("${JWT_SECRET}", SECRET)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET")
                .hasMessageContaining("profil dev");
    }

    @Test
    @DisplayName("Un pepper non résolu est signalé de la même façon")
    void pepperNonResolu() {
        assertThatThrownBy(() -> config.jwtSigningKey(proprietes(SECRET, "${OTP_PEPPER}")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("OTP_PEPPER")
                .hasMessageContaining("profil dev");
    }

    @Test
    @DisplayName("Un secret présent mais illisible dit ce qu'on attend")
    void secretNonBase64() {
        assertThatThrownBy(() -> config.jwtSigningKey(proprietes("pas du base64 !!", SECRET)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Base64");
    }

    @Test
    @DisplayName("Un secret trop court est refusé")
    void secretTropCourt() {
        assertThatThrownBy(() -> config.jwtSigningKey(proprietes("dHJvcCBjb3VydA==", SECRET)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 octets");
    }

    @Test
    @DisplayName("Un pepper trop court est refusé")
    void pepperTropCourt() {
        assertThatThrownBy(() -> config.jwtSigningKey(proprietes(SECRET, "court")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("OTP_PEPPER");
    }

    @Test
    @DisplayName("Des secrets valides produisent une clé HMAC")
    void secretsValides() {
        assertThat(config.jwtSigningKey(proprietes(SECRET, SECRET)).getAlgorithm())
                .isEqualTo("HmacSHA256");
    }

    private static AuthProperties proprietes(String secret, String pepper) {
        return new AuthProperties("rakire", secret, pepper,
                Duration.ofMinutes(15), Duration.ofDays(30), Duration.ofMinutes(5),
                5, Duration.ofSeconds(60), 5, 13, 16, 18, 18);
    }
}
