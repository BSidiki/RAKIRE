package com.rakire.service;

import com.rakire.domain.enums.RakireRoomStatus;
import com.rakire.repository.RakireRoomRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Étapes transactionnelles de {@link RakireRoomJob}, dans un bean séparé : appelées depuis
 * leur propre classe, elles n'auraient aucune transaction (voir le CLAUDE.md).
 */
@Component
public class RakireRoomSteps {

    /** Un salon accepté mais jamais ouvert est abandonné passé ce délai après son horaire. */
    static final Duration ABANDON = Duration.ofHours(2);

    private final RakireRoomRepository salons;
    private final Clock clock;

    public RakireRoomSteps(RakireRoomRepository salons, Clock clock) {
        this.salons = salons;
        this.clock = clock;
    }

    /** Le silence ne vaut jamais accord : une invitation sans réponse expire. */
    @Transactional
    public int expirerLesInvitations() {
        return salons.expirerLesInvitations(RakireRoomStatus.EXPIRED, RakireRoomStatus.PROPOSED,
                Instant.now(clock));
    }

    /** Un salon que personne n'a ouvert à temps ne reste pas « à venir » éternellement. */
    @Transactional
    public int abandonnerLesNonOuverts() {
        return salons.abandonnerLesNonOuverts(RakireRoomStatus.EXPIRED, RakireRoomStatus.ACCEPTED,
                Instant.now(clock).minus(ABANDON));
    }
}
