package com.rakire.transcription;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * Consommation mensuelle envoyée au fournisseur de transcription.
 *
 * <p>Table à une seule colonne compteur, sans entité : même choix que {@code view_events},
 * manipulée par un incrément atomique en SQL. Deux transcriptions simultanées lues puis
 * réécrites depuis l'application compteraient pour une seule.
 *
 * <p>En base et non en mémoire : un plafond mensuel remis à zéro à chaque redémarrage ne
 * serait pas un plafond. Le compteur est aussi partagé entre instances, contrairement aux
 * compteurs de débit (R14).
 */
@Component
public class TranscriptionUsage {

    private final JdbcTemplate jdbc;

    public TranscriptionUsage(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Impute des secondes au mois en cours.
     *
     * @return le total consommé après imputation
     */
    public long consommer(LocalDate mois, long secondes) {
        Long total = jdbc.queryForObject("""
                insert into transcription_usage (period, seconds_used)
                values (?, ?)
                on conflict (period) do update
                  set seconds_used = transcription_usage.seconds_used + excluded.seconds_used
                returning seconds_used
                """, Long.class, mois, secondes);
        return total == null ? 0 : total;
    }

    /** Total consommé pour ce mois, sans rien imputer. */
    public long consomme(LocalDate mois) {
        Long total = jdbc.queryForObject(
                "select coalesce(max(seconds_used), 0) from transcription_usage where period = ?",
                Long.class, mois);
        return total == null ? 0 : total;
    }
}
