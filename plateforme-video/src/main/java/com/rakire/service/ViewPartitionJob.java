package com.rakire.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * Crée à l'avance les partitions mensuelles de {@code view_events}.
 *
 * <p>Sans cela, les visionnages d'un mois sans partition tombent dans la partition par
 * défaut : le partitionnement ne sert plus à rien, et il devient ensuite <strong>impossible
 * de créer la partition de ce mois</strong>, PostgreSQL refusant d'en attacher une dont les
 * lignes sont déjà dans DEFAULT. C'est précisément l'incident R7, qu'une migration a dû
 * réparer — ce job existe pour qu'il ne se reproduise pas.
 *
 * <p>Plusieurs mois d'avance : même si le job ne tourne pas pendant un moment, ou si
 * l'application reste arrêtée, les écritures continuent d'atterrir au bon endroit.
 */
@Component
public class ViewPartitionJob {

    private static final Logger log = LoggerFactory.getLogger(ViewPartitionJob.class);

    /** Marge confortable : un oubli de plusieurs mois reste sans conséquence. */
    private static final int MOIS_D_AVANCE = 6;

    private static final DateTimeFormatter SUFFIXE = DateTimeFormatter.ofPattern("yyyy_MM");

    private final JdbcTemplate jdbc;
    private final Clock clock;

    public ViewPartitionJob(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** Une fois par jour, et au démarrage via {@code initialDelay} implicite du planificateur. */
    @Scheduled(cron = "0 15 4 * * *")
    public void creerLesPartitionsAVenir() {
        LocalDate mois = LocalDate.now(clock).withDayOfMonth(1);
        for (int i = 0; i <= MOIS_D_AVANCE; i++) {
            creerSiAbsente(mois.plusMonths(i));
        }
    }

    private void creerSiAbsente(LocalDate mois) {
        String nom = "view_events_" + mois.format(SUFFIXE);
        Boolean existe = jdbc.queryForObject(
                "select exists(select 1 from pg_tables where tablename = ?)", Boolean.class, nom);
        if (Boolean.TRUE.equals(existe)) {
            return;
        }
        try {
            // Noms construits à partir d'une date, jamais d'une entrée utilisateur.
            jdbc.execute("CREATE TABLE " + nom + " PARTITION OF view_events FOR VALUES FROM ('"
                    + mois + "') TO ('" + mois.plusMonths(1) + "')");
            log.info("Partition de visionnages créée : {}", nom);
        } catch (RuntimeException e) {
            // Deux instances peuvent tenter la création en même temps ; la seconde échoue
            // sans conséquence. Une erreur persistante mérite en revanche d'être vue.
            log.warn("Partition {} non créée : {}", nom, e.getMessage());
        }
    }
}
