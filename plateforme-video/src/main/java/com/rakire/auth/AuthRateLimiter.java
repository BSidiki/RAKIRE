package com.rakire.auth;

import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.ratelimit.IpKeys;
import com.rakire.ratelimit.RateLimitProperties;
import com.rakire.ratelimit.RateLimiter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Limites de débit des opérations d'authentification, et budget global d'envoi de SMS.
 *
 * <p>Regroupées ici pour que les services d'authentification restent lisibles et que la
 * journalisation des déclenchements soit uniforme. Tout numéro écrit dans les journaux est
 * masqué (voir {@link PhoneNumbers#mask}).
 */
@Component
public class AuthRateLimiter {

    private static final Logger log = LoggerFactory.getLogger(AuthRateLimiter.class);

    private static final String SMS_BUDGET_KEY = "sms:global";

    private final RateLimiter limiter;
    private final RateLimitProperties properties;

    public AuthRateLimiter(RateLimiter limiter, RateLimitProperties properties) {
        this.limiter = limiter;
        this.properties = properties;
    }

    /** Limites d'une demande de code : par adresse, puis par réseau. */
    public void checkRequestOtp(String clientIp, String phone) {
        if (!properties.enabled()) {
            return;
        }
        enforce("requestOtp/ip", IpKeys.address(clientIp), properties.requestOtpPerIp(), clientIp, phone);
        enforce("requestOtp/reseau", IpKeys.network(clientIp), properties.requestOtpPerNetwork(), clientIp, phone);
    }

    /** Limite de vérification d'un code, par adresse. */
    public void checkVerifyOtp(String clientIp, String phone) {
        if (!properties.enabled()) {
            return;
        }
        enforce("verifyOtp/ip", IpKeys.address(clientIp), properties.verifyOtpPerIp(), clientIp, phone);
    }

    /**
     * Consomme une unité du budget global de SMS. À appeler <strong>juste avant</strong>
     * l'envoi, pour qu'un refus survenu plus tôt ne consomme pas le budget.
     *
     * <p>Dernier rempart : il protège la facture même si les limites par adresse sont
     * contournées, par exemple depuis un réseau d'appareils compromis.
     */
    public void consumeSmsBudget(String phone) {
        if (!properties.enabled()) {
            return;
        }
        RateLimitProperties.SmsBudget budget = properties.smsBudget();
        RateLimiter.Decision decision = limiter.tryConsume(SMS_BUDGET_KEY,
                new RateLimitProperties.Quota(budget.limit(), budget.window()));

        if (!decision.allowed()) {
            log.error("Budget SMS épuisé : {} envois sur {} par {}. Aucun SMS ne partira "
                            + "avant {} s. Numéro concerné : {}",
                    decision.used(), decision.limit(), budget.window(),
                    decision.retryAfter().toSeconds(), PhoneNumbers.mask(phone));
            throw new ApiException(ErrorCode.SMS_BUDGET_EXHAUSTED,
                    "Service temporairement indisponible, réessayez plus tard");
        }

        if (decision.usedFraction() >= budget.alertAt()) {
            log.warn("Budget SMS à {} % : {} envois sur {} par {}. Vérifier s'il s'agit d'un abus.",
                    Math.round(decision.usedFraction() * 100),
                    decision.used(), decision.limit(), budget.window());
        }
    }

    private void enforce(String limite, String key, RateLimitProperties.Quota quota,
                         String clientIp, String phone) {
        RateLimiter.Decision decision = limiter.tryConsume(key, quota);
        if (decision.allowed()) {
            return;
        }
        log.warn("Limite {} atteinte : clé={} ip={} numéro={} ({} sur {}), nouvelle tentative dans {} s",
                limite, key, clientIp == null ? "inconnue" : clientIp, PhoneNumbers.mask(phone),
                decision.used(), decision.limit(), decision.retryAfter().toSeconds());
        throw ApiException.tooManyRequests(decision.retryAfter());
    }
}
