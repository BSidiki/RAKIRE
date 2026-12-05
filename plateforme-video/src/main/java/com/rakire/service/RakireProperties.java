package com.rakire.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Réglages des duels rakiré.
 *
 * @param invitationTtl  délai laissé à l'adversaire pour accepter. Passé ce délai
 *                       l'invitation expire : l'absence de réponse vaut refus, jamais
 *                       accord (règle 4.1, le duel exige le consentement des deux parties)
 * @param votingDuration durée du vote, à compter de l'acceptation
 */
@ConfigurationProperties(prefix = "app.rakire")
public record RakireProperties(Duration invitationTtl, Duration votingDuration) {

    public RakireProperties {
        if (invitationTtl == null || invitationTtl.isZero() || invitationTtl.isNegative()) {
            throw new IllegalStateException("app.rakire.invitation-ttl est obligatoire et doit être positif");
        }
        if (votingDuration == null || votingDuration.isZero() || votingDuration.isNegative()) {
            throw new IllegalStateException("app.rakire.voting-duration est obligatoire et doit être positive");
        }
    }
}
