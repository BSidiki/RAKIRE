package com.rakire.transcription;

import com.rakire.domain.transcription.TranscriptionJob;
import com.rakire.repository.TranscriptionJobRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Reprend les transcriptions en attente.
 *
 * <p>Asynchrone et distinct du transcodage : une vidéo est publiée dès que ses qualités
 * sont prêtes, et sa transcription arrive ensuite — ou jamais, sans conséquence.
 *
 * <p>Mono-instance, comme le transcodage (R21).
 */
@Component
public class TranscriptionJobRunner {

    private static final int PAR_PASSAGE = 3;

    private final AtomicBoolean enCours = new AtomicBoolean(false);

    private final TranscriptionJobRepository jobs;
    private final TranscriptionService service;
    private final TranscriptionProperties properties;
    private final Clock clock;

    public TranscriptionJobRunner(TranscriptionJobRepository jobs, TranscriptionService service,
                                  TranscriptionProperties properties, Clock clock) {
        this.jobs = jobs;
        this.service = service;
        this.properties = properties;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "PT1M")
    public void reprendre() {
        if (!properties.enabled() || !enCours.compareAndSet(false, true)) {
            return;
        }
        try {
            for (TranscriptionJob job : jobs.aReprendre(Instant.now(clock), PageRequest.of(0, PAR_PASSAGE))) {
                service.executer(job);
            }
        } finally {
            enCours.set(false);
        }
    }
}
