package com.rakire.service;

import com.rakire.domain.enums.RankingPeriod;
import com.rakire.domain.enums.RankingScope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneOffset;

/**
 * Déclenche le recalcul des classements par ville et par pays.
 *
 * <p><strong>Pourquoi un job et pas une requête à la lecture</strong> : le score d'une
 * période s'obtient en agrégeant trois tables d'événements, dont {@code view_events}, la
 * plus volumineuse de la base. Le faire à chaque consultation d'un classement public
 * mettrait la base à genoux ; le faire une fois par heure suffit largement pour un
 * palmarès.
 *
 * <p>Les compteurs dénormalisés des vidéos ne servent à rien ici : ils sont cumulatifs
 * depuis la publication, alors qu'un classement hebdomadaire ne veut que la semaine. Seules
 * les tables d'événements, qui portent une date, permettent de découper le temps.
 *
 * <p>Le calcul lui-même vit dans {@link RankingSteps}, <strong>un autre bean</strong> :
 * appelée depuis cette classe, une méthode {@code @Transactional} ne passerait pas par le
 * proxy Spring et perdrait son atomicité.
 */
@Component
public class RankingJob {

    private static final Logger log = LoggerFactory.getLogger(RankingJob.class);

    private final RankingSteps etapes;
    private final Clock clock;

    public RankingJob(RankingSteps etapes, Clock clock) {
        this.etapes = etapes;
        this.clock = clock;
    }

    /** Une fois par heure : un palmarès n'a pas besoin d'être à la seconde. */
    @Scheduled(cron = "0 5 * * * *")
    public void recalculerLesPeriodesEnCours() {
        for (RankingPeriod periode : RankingPeriod.values()) {
            LocalDate debut = debutDe(periode, LocalDate.now(clock.withZone(ZoneOffset.UTC)));
            int villes = etapes.recalculer(RankingScope.CITY, periode, debut);
            int pays = etapes.recalculer(RankingScope.COUNTRY, periode, debut);
            log.debug("Classements {} du {} : {} entrée(s) par ville, {} par pays",
                    periode, debut, villes, pays);
        }
    }

    /**
     * Recalcule un classement.
     *
     * <p>Conservée pour les tests et une reprise manuelle ; délègue au bean qui porte la
     * transaction.
     *
     * @return le nombre d'entrées inscrites
     */
    public int recalculer(RankingScope portee, RankingPeriod periode, LocalDate debut) {
        return etapes.recalculer(portee, periode, debut);
    }

    /** Lundi de la semaine, ou premier jour du mois. */
    static LocalDate debutDe(RankingPeriod periode, LocalDate jour) {
        return periode == RankingPeriod.WEEK
                ? jour.with(DayOfWeek.MONDAY)
                : jour.withDayOfMonth(1);
    }
}
