package com.rakire.repository;

import com.rakire.domain.enums.DuelStatus;
import com.rakire.domain.rakire.RakireDuel;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface RakireDuelRepository extends JpaRepository<RakireDuel, UUID> {

    /** Invitations en attente reçues par un utilisateur. */
    List<RakireDuel> findByOpponentIdAndStatusOrderByCreatedAtDesc(UUID opponentId, DuelStatus status);

    /** Duels dont le vote est terminé, à clôturer par un job planifié. */
    List<RakireDuel> findByStatusAndVotingEndsAtBefore(DuelStatus status, Instant now);

    /**
     * Un défi est-il déjà en attente entre ces deux personnes ?
     *
     * <p>Sans ce garde-fou, défier quelqu'un en boucle remplirait ses invitations : le
     * consentement exigé par la règle 4.1 deviendrait du harcèlement.
     */
    boolean existsByChallengerIdAndOpponentIdAndStatus(UUID challengerId, UUID opponentId,
                                                       DuelStatus status);

    /** Duels d'une alliance dans ces états, pour agir à la suspension de celle-ci. */
    @Query("""
           select d from RakireDuel d
           where d.alliance.id = :allianceId and d.status in :statuts
           """)
    List<RakireDuel> parAlliance(@Param("allianceId") Integer allianceId,
                                 @Param("statuts") java.util.Collection<DuelStatus> statuts);

    /**
     * Duels en cours de vote, celui qui se termine le plus tôt d'abord.
     *
     * <p>L'ordre a un sens pour le spectateur : il met en avant ce sur quoi il lui reste
     * peu de temps pour voter. Il est aussi le seul porté par un index
     * ({@code idx_duels_active}).
     *
     * <p>Première page et page suivante séparées, comme partout : un curseur absent laisse
     * PostgreSQL sans moyen de typer le paramètre (R29).
     */
    @Query("""
           select d from RakireDuel d
           where d.status = :statut and d.hiddenAt is null
           order by d.votingEndsAt asc, d.id asc
           """)
    List<RakireDuel> activeFirst(@Param("statut") DuelStatus statut, Pageable page);

    /** Page suivante des duels en cours. Voir {@link #activeFirst}. */
    @Query("""
           select d from RakireDuel d
           where d.status = :statut and d.hiddenAt is null
             and (d.votingEndsAt > :apresDate
                  or (d.votingEndsAt = :apresDate and d.id > :apresId))
           order by d.votingEndsAt asc, d.id asc
           """)
    List<RakireDuel> activeAfter(@Param("statut") DuelStatus statut,
                                 @Param("apresDate") Instant apresDate,
                                 @Param("apresId") UUID apresId,
                                 Pageable page);

    /**
     * Incrément atomique des votes : deux votes simultanés ne doivent pas s'écraser.
     *
     * <p>{@code clearAutomatically} et {@code flushAutomatically} sont indispensables —
     * sans eux, la mutation renvoie le duel tel qu'il était avant le vote, et le votant
     * croit que son vote n'a pas été pris en compte.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update RakireDuel d set d.challengerVotes = d.challengerVotes + 1 where d.id = :id")
    int incrementChallengerVotes(@Param("id") UUID id);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update RakireDuel d set d.opponentVotes = d.opponentVotes + 1 where d.id = :id")
    int incrementOpponentVotes(@Param("id") UUID id);

    /**
     * Expire en masse les invitations non acceptées à temps.
     *
     * <p>Les statuts sont <strong>liés en paramètres</strong> et non écrits dans la
     * requête : un littéral d'enum est rendu par Hibernate sous une forme que PostgreSQL
     * ne reconnaît pas pour un type ENUM natif (R19).
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
           update RakireDuel d set d.status = :expire
           where d.status = :enAttente and d.expiresAt < :maintenant
           """)
    int expirePending(@Param("expire") DuelStatus expire,
                      @Param("enAttente") DuelStatus enAttente,
                      @Param("maintenant") Instant maintenant);
}
