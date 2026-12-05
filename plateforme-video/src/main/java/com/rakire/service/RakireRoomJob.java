package com.rakire.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Fait avancer les salons que plus personne ne touche. */
@Component
public class RakireRoomJob {

    private final RakireRoomSteps etapes;

    public RakireRoomJob(RakireRoomSteps etapes) {
        this.etapes = etapes;
    }

    @Scheduled(fixedDelayString = "PT1M")
    public void faireAvancerLesSalons() {
        etapes.expirerLesInvitations();
        etapes.abandonnerLesNonOuverts();
    }
}
