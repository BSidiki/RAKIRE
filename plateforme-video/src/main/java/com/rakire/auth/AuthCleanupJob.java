package com.rakire.auth;

import com.rakire.repository.OtpChallengeRepository;
import com.rakire.repository.RefreshTokenRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

/** Purge nocturne des codes OTP et des jetons expirés. */
@Component
public class AuthCleanupJob {

    private final OtpChallengeRepository challenges;
    private final RefreshTokenRepository refreshTokens;

    public AuthCleanupJob(OtpChallengeRepository challenges, RefreshTokenRepository refreshTokens) {
        this.challenges = challenges;
        this.refreshTokens = refreshTokens;
    }

    @Scheduled(cron = "0 17 3 * * *")
    @Transactional
    public void purge() {
        Instant now = Instant.now();
        challenges.deleteCreatedBefore(now.minus(Duration.ofDays(1)));
        refreshTokens.deleteExpiredBefore(now.minus(Duration.ofDays(7)));
    }
}
