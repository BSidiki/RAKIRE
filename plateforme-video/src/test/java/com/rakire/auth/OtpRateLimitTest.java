package com.rakire.auth;

import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.support.PostgresTestcontainer;
import com.rakire.support.TestSecrets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * Limitation du débit de {@code requestOtp}.
 *
 * <p>L'assertion qui compte n'est pas le code d'erreur, mais le fait que
 * <strong>plus aucun SMS ne parte</strong> une fois le quota atteint : c'est la facture
 * qu'on protège, pas la politesse de la réponse.
 */
@SpringBootTest
@Import(PostgresTestcontainer.class)
class OtpRateLimitTest {

    private static final int QUOTA_PAR_IP = 3;

    private static final AtomicLong SEQUENCE = new AtomicLong();

    @DynamicPropertySource
    static void configuration(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
        // Quota resserré : le test reste lisible sans boucler vingt fois.
        registry.add("app.rate-limit.request-otp-per-ip.limit", () -> QUOTA_PAR_IP);
        registry.add("app.rate-limit.request-otp-per-network.limit", () -> 1000);
        // Le délai de renvoi par numéro viendrait masquer la limite par IP : on l'annule,
        // chaque appel utilisant de toute façon un numéro différent.
        registry.add("app.auth.otp-resend-delay", () -> "0s");
    }

    /** Remplace UnconfiguredSmsSender, qui refuse d'envoyer hors profil dev. */
    @MockitoBean
    SmsSender smsSender;

    @Autowired
    OtpService otpService;

    @Test
    @DisplayName("Au-delà du quota par IP, plus aucun SMS n'est envoyé")
    void cesseDEnvoyerDesSmsAuDelaDuQuota() {
        String ip = "41.203.10.7";

        for (int i = 0; i < QUOTA_PAR_IP; i++) {
            otpService.requestOtp(numero(), ip);
        }
        verify(smsSender, times(QUOTA_PAR_IP)).send(org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString());

        org.mockito.Mockito.clearInvocations(smsSender);

        assertThatThrownBy(() -> otpService.requestOtp(numero(), ip))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.TOO_MANY_REQUESTS);

        verify(smsSender, never()).send(org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    @DisplayName("Une autre adresse conserve son propre quota")
    void neBloquePasLesAutresAdresses() {
        String saturee = "41.203.20.7";
        for (int i = 0; i < QUOTA_PAR_IP + 1; i++) {
            try {
                otpService.requestOtp(numero(), saturee);
            } catch (ApiException attendu) {
                // la dernière dépasse le quota
            }
        }

        // /24 différent, pour ne pas buter sur le quota de réseau.
        assertThat(otpService.requestOtp(numero(), "41.203.30.7")).isNotNull();
    }

    @Test
    @DisplayName("Un numéro hors des pays desservis est refusé sans envoi")
    void refuseLesPaysNonDesservis() {
        org.mockito.Mockito.clearInvocations(smsSender);

        assertThatThrownBy(() -> otpService.requestOtp("+33612345678", "41.203.40.7"))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.SMS_COUNTRY_NOT_SUPPORTED);

        verify(smsSender, never()).send(org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString());
    }

    /** Un numéro burkinabè distinct à chaque appel, pour isoler la limite par IP. */
    private static String numero() {
        return String.format("+22670%06d", SEQUENCE.incrementAndGet());
    }
}
