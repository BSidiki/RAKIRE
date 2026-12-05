package com.rakire.auth;

import com.rakire.domain.auth.OtpChallenge;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.OtpChallengeRepository;
import com.rakire.security.AuthProperties;
import com.rakire.security.Hashing;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;

@Service
public class OtpService {

    private static final int CODE_LENGTH = 6;

    private final OtpChallengeRepository challenges;
    private final SmsSender sms;
    private final AuthProperties props;
    private final AuthRateLimiter rateLimiter;
    private final SmsProperties smsProperties;

    public OtpService(OtpChallengeRepository challenges, SmsSender sms, AuthProperties props,
                      AuthRateLimiter rateLimiter, SmsProperties smsProperties) {
        this.challenges = challenges;
        this.sms = sms;
        this.props = props;
        this.rateLimiter = rateLimiter;
        this.smsProperties = smsProperties;
    }

    /**
     * Envoie un code. La réponse est identique que le numéro ait un compte ou non,
     * pour ne pas révéler qui est inscrit.
     *
     * <p>Les contrôles sont ordonnés du moins coûteux au plus coûteux, et surtout de façon
     * qu'aucun SMS facturé ne parte avant que toutes les limites aient été franchies.
     */
    @Transactional
    public OtpRequestResult requestOtp(String rawPhone, String clientIp) {
        String phone = PhoneNumbers.normalize(rawPhone);

        if (!smsProperties.allows(phone)) {
            throw new ApiException(ErrorCode.SMS_COUNTRY_NOT_SUPPORTED,
                    "Ce pays n'est pas encore desservi par la plateforme");
        }
        rateLimiter.checkRequestOtp(clientIp, phone);

        Instant now = Instant.now();

        Optional<OtpChallenge> last = challenges.findFirstByPhoneOrderByCreatedAtDesc(phone);
        if (last.isPresent()) {
            Instant allowedAt = last.get().getCreatedAt().plus(props.otpResendDelay());
            if (now.isBefore(allowedAt)) {
                throw ApiException.tooManyRequests(Duration.between(now, allowedAt));
            }
        }
        if (challenges.countByPhoneAndCreatedAtAfter(phone, now.minus(Duration.ofHours(1))) >= props.otpMaxPerHour()) {
            throw ApiException.tooManyRequests(Duration.ofHours(1));
        }

        challenges.invalidateActive(phone, now);
        String code = Hashing.randomDigits(CODE_LENGTH);
        challenges.save(new OtpChallenge(phone, hash(phone, code), now.plus(props.otpTtl())));

        // Dernier contrôle, juste avant la dépense : un refus survenu plus haut ne doit
        // pas avoir entamé le budget.
        rateLimiter.consumeSmsBudget(phone);

        sms.send(phone, "Votre code de vérification : " + code
                + ". Il expire dans " + props.otpTtl().toMinutes() + " minutes. Ne le partagez avec personne.");

        return new OtpRequestResult((int) props.otpTtl().toSeconds(), (int) props.otpResendDelay().toSeconds());
    }

    /**
     * Vérifie le code sans le consommer. Doit être appelée dans une transaction qui NE s'annule PAS
     * sur ApiException, sinon le compteur de tentatives échouées serait perdu (force brute possible).
     */
    public OtpChallenge checkCode(String phone, String code, String clientIp) {
        rateLimiter.checkVerifyOtp(clientIp, phone);
        Instant now = Instant.now();
        OtpChallenge challenge = challenges.findFirstByPhoneAndConsumedAtIsNullOrderByCreatedAtDesc(phone)
                .filter(c -> !c.isExpired(now))
                .orElseThrow(() -> new ApiException(ErrorCode.OTP_EXPIRED,
                        "Code expiré ou inexistant, demandez-en un nouveau"));

        if (challenge.getAttempts() >= props.otpMaxAttempts()) {
            challenge.consume(now);
            throw tooManyAttempts();
        }

        String submitted = code == null ? "" : code.trim();
        if (!Hashing.constantTimeEquals(challenge.getCodeHash(), hash(phone, submitted))) {
            challenge.registerFailedAttempt();
            int remaining = props.otpMaxAttempts() - challenge.getAttempts();
            if (remaining <= 0) {
                challenge.consume(now);
                throw tooManyAttempts();
            }
            throw new ApiException(ErrorCode.OTP_INVALID, "Code incorrect",
                    Map.of("remainingAttempts", remaining));
        }
        return challenge;
    }

    private String hash(String phone, String code) {
        return Hashing.hmacSha256Hex(props.otpPepper(), phone + ":" + code);
    }

    private static ApiException tooManyAttempts() {
        return new ApiException(ErrorCode.OTP_TOO_MANY_ATTEMPTS,
                "Trop de tentatives, demandez un nouveau code");
    }
}
