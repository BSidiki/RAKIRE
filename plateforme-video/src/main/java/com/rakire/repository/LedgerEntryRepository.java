package com.rakire.repository;

import com.rakire.domain.monetization.LedgerEntry;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Grand livre, en <strong>ajout seul</strong> (règle 4.3).
 *
 * <p>Aucune méthode de modification ni de suppression n'est exposée, et il ne faut pas en
 * ajouter : corriger une écriture se fait par une écriture inverse de type
 * {@code ADJUSTMENT}, jamais en réécrivant l'historique.
 */
public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, Long> {

    /**
     * Relevé d'un utilisateur, du plus récent au plus ancien.
     *
     * <p>Première page et page suivante séparées : un curseur absent laisse PostgreSQL sans
     * moyen de typer le paramètre (R29).
     */
    @Query("""
           select l from LedgerEntry l
           where l.userId = :userId
           order by l.createdAt desc, l.id desc
           """)
    List<LedgerEntry> pageFirst(@Param("userId") UUID userId, Pageable page);

    /** Page suivante. Voir {@link #pageFirst}. */
    @Query("""
           select l from LedgerEntry l
           where l.userId = :userId
             and (l.createdAt < :apresDate
                  or (l.createdAt = :apresDate and l.id < :apresId))
           order by l.createdAt desc, l.id desc
           """)
    List<LedgerEntry> pageAfter(@Param("userId") UUID userId,
                                @Param("apresDate") Instant apresDate,
                                @Param("apresId") Long apresId,
                                Pageable page);
}
