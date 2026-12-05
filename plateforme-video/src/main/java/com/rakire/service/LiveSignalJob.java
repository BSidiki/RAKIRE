package com.rakire.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * Termine les directs dont la vidéo ne circule plus.
 *
 * <p>Sans lui, un hôte dont le téléphone s'éteint, perd le réseau pour de bon ou ferme
 * l'application laisserait un direct « en cours » éternellement, vide, en tête de la
 * liste — et ses spectateurs devant un lecteur qui attend.
 */
@Component
public class LiveSignalJob {

    private static final Logger log = LoggerFactory.getLogger(LiveSignalJob.class);

    private final LiveSignalSteps etapes;
    private final LiveIngestService ingestion;

    public LiveSignalJob(LiveSignalSteps etapes, LiveIngestService ingestion) {
        this.etapes = etapes;
        this.ingestion = ingestion;
    }

    /** @return le nombre de directs terminés */
    @Scheduled(fixedDelayString = "PT30S")
    public int terminerLesDirectsSansSignal() {
        List<UUID> aTerminer = etapes.directsATerminer();
        int termines = 0;
        for (UUID id : aTerminer) {
            // Un direct à la fois, chacun dans sa transaction : l'échec de l'un ne retient
            // pas les autres.
            try {
                if (ingestion.terminer(id)) {
                    termines++;
                }
            } catch (RuntimeException e) {
                log.warn("Direct {} non terminé : {}", id, e.toString());
            }
        }
        return termines;
    }
}
