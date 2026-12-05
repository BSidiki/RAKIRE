package com.rakire.service;

import com.rakire.domain.enums.LiveStatus;
import com.rakire.domain.live.LiveStream;
import com.rakire.repository.LiveStreamRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Étapes transactionnelles de {@link LiveSignalJob}, dans un bean séparé : appelées depuis
 * leur propre classe, elles n'auraient aucune transaction (voir le CLAUDE.md).
 */
@Component
public class LiveSignalSteps {

    private final LiveStreamRepository lives;
    private final LiveProperties properties;
    private final Clock clock;

    public LiveSignalSteps(LiveStreamRepository lives, LiveProperties properties, Clock clock) {
        this.lives = lives;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Les directs à terminer : signal perdu depuis plus que le délai de grâce, ou ouverts
     * depuis longtemps sans qu'aucune image ne soit jamais arrivée.
     */
    @Transactional(readOnly = true)
    public List<UUID> directsATerminer() {
        Instant maintenant = Instant.now(clock);
        List<LiveStream> perdus = lives.findByStatusAndSignalLostAtBefore(
                LiveStatus.LIVE, maintenant.minus(properties.signalGrace()));
        List<LiveStream> abandonnes = lives.findByStatusAndPlaybackKeyIsNullAndStartedAtBefore(
                LiveStatus.LIVE, maintenant.minus(properties.abandonAfter()));
        return java.util.stream.Stream.concat(perdus.stream(), abandonnes.stream())
                .map(LiveStream::getId)
                .distinct()
                .toList();
    }
}
