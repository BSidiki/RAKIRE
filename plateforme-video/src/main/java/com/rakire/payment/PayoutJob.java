package com.rakire.payment;

import com.rakire.domain.monetization.Payout;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Engage les retraits demandés auprès de l'opérateur.
 *
 * <p>Séparé de la demande à dessein : un créateur qui demande un retrait ne doit pas
 * attendre que l'opérateur réponde, et un opérateur indisponible ne doit pas faire échouer
 * sa demande. La somme est déjà débitée, le versement suivra.
 *
 * <p>Chaque versement dans sa propre transaction : l'échec de l'un ne doit pas annuler ceux
 * qui sont déjà partis.
 */
@Component
public class PayoutJob {

    private static final Logger log = LoggerFactory.getLogger(PayoutJob.class);

    /** Par passage : borne le travail d'une exécution, le reste attend la suivante. */
    private static final int PAR_PASSAGE = 50;

    private final PayoutService retraits;

    public PayoutJob(PayoutService retraits) {
        this.retraits = retraits;
    }

    @Scheduled(fixedDelayString = "PT1M")
    public void engagerLesRetraits() {
        int engages = engager();
        if (engages > 0) {
            log.info("{} versement(s) engagé(s)", engages);
        }
    }

    /** @return le nombre de versements engagés */
    public int engager() {
        List<Payout> attente = retraits.aEngager(PAR_PASSAGE);
        for (Payout retrait : attente) {
            try {
                retraits.engager(retrait.getId());
            } catch (RuntimeException e) {
                log.warn("Versement {} non engagé : {}", retrait.getId(), e.toString());
            }
        }
        return attente.size();
    }
}
