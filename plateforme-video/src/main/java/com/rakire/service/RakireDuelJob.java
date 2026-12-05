package com.rakire.service;

import com.rakire.domain.enums.DuelStatus;
import com.rakire.domain.rakire.RakireDuel;
import com.rakire.repository.RakireDuelRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * Fait avancer les duels que plus personne ne touche.
 *
 * <p>Deux échéances, toutes deux silencieuses sans ce job : une invitation à laquelle
 * personne ne répond resterait éternellement « en attente », et un duel dont le vote est
 * terminé n'aurait jamais de gagnant. Les deux états sont invisibles pour l'utilisateur,
 * qui verrait simplement un duel figé.
 *
 * <p>Une <strong>absence de réponse vaut expiration, jamais accord</strong> : le
 * consentement exigé par la règle 4.1 ne peut pas être obtenu par le silence.
 */
@Component
public class RakireDuelJob {

    private static final Logger log = LoggerFactory.getLogger(RakireDuelJob.class);

    private final RakireDuelRepository duels;
    private final RakireService rakire;
    private final RakireDuelSteps etapes;
    private final Clock clock;

    public RakireDuelJob(RakireDuelRepository duels, RakireService rakire,
                         RakireDuelSteps etapes, Clock clock) {
        this.duels = duels;
        this.rakire = rakire;
        this.etapes = etapes;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "PT1M")
    public void faireAvancerLesDuels() {
        expirerLesInvitations();
        cloturerLesVotes();
    }

    /**
     * Expire les invitations sans réponse.
     *
     * <p>Délègue à {@link RakireDuelSteps} : écrite ici, la méthode transactionnelle ne
     * passerait pas par le proxy Spring et n'obtiendrait aucune transaction.
     *
     * @return le nombre d'invitations expirées
     */
    public int expirerLesInvitations() {
        return etapes.expirerLesInvitations();
    }

    /**
     * Clôture les votes terminés, un duel à la fois.
     *
     * <p>Chacun dans sa transaction : la clôture prévient les deux participants, et l'échec
     * d'un duel ne doit pas annuler les résultats déjà publiés des autres.
     *
     * @return le nombre de duels clôturés
     */
    public int cloturerLesVotes() {
        List<RakireDuel> aCloturer =
                duels.findByStatusAndVotingEndsAtBefore(DuelStatus.ACTIVE, Instant.now(clock));
        for (RakireDuel duel : aCloturer) {
            try {
                rakire.cloturer(duel.getId());
            } catch (RuntimeException e) {
                log.warn("Duel {} non clôturé : {}", duel.getId(), e.toString());
            }
        }
        return aCloturer.size();
    }
}
