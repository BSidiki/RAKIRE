package com.rakire.service;

import com.rakire.domain.enums.DuelStatus;
import com.rakire.repository.RakireDuelRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

/**
 * Étapes transactionnelles de {@link RakireDuelJob}.
 *
 * <p>Dans un bean séparé, et c'est la seule raison d'être de cette classe : une méthode
 * {@code @Transactional} appelée depuis sa propre classe ne passe pas par le proxy Spring,
 * et son annotation reste sans effet. Le job échouait alors sur « No EntityManager with
 * actual transaction available » — et seulement une fois planifié, puisque les tests
 * appelaient la méthode de l'extérieur, donc à travers le proxy.
 */
@Component
public class RakireDuelSteps {

    private static final Logger log = LoggerFactory.getLogger(RakireDuelSteps.class);

    private final RakireDuelRepository duels;
    private final Clock clock;

    public RakireDuelSteps(RakireDuelRepository duels, Clock clock) {
        this.duels = duels;
        this.clock = clock;
    }

    /**
     * Expire les invitations auxquelles personne n'a répondu.
     *
     * @return le nombre d'invitations expirées
     */
    @Transactional
    public int expirerLesInvitations() {
        int expirees = duels.expirePending(DuelStatus.EXPIRED, DuelStatus.PENDING, Instant.now(clock));
        if (expirees > 0) {
            log.debug("{} invitation(s) de duel expirée(s)", expirees);
        }
        return expirees;
    }
}
