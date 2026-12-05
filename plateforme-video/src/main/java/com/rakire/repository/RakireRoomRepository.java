package com.rakire.repository;

import com.rakire.domain.enums.RakireRoomStatus;
import com.rakire.domain.rakire.RakireRoom;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RakireRoomRepository extends JpaRepository<RakireRoom, UUID> {

    /** Verrouillé : deux modérateurs qui prennent le même salon s'ordonnent. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from RakireRoom r where r.id = :id")
    Optional<RakireRoom> findForUpdate(@Param("id") UUID id);

    boolean existsByProposerIdAndInviteeIdAndStatus(UUID proposerId, UUID inviteeId, RakireRoomStatus status);

    /** Les salons d'une personne, comme hôte ou comme modérateur, les plus récents d'abord. */
    @Query("""
           select r from RakireRoom r
           where (r.proposer.id = :moi or r.invitee.id = :moi or r.moderator.id = :moi)
             and r.status in :statuts
           order by r.scheduledAt asc, r.id asc
           """)
    List<RakireRoom> mesSalons(@Param("moi") UUID moi,
                               @Param("statuts") Collection<RakireRoomStatus> statuts);

    /**
     * L'agenda public : salons en cours puis à venir. Première page et suite séparées : un
     * curseur absent laisse PostgreSQL sans moyen de typer le paramètre (R29).
     */
    @Query("""
           select r from RakireRoom r
           where r.status in :statuts
           order by r.scheduledAt asc, r.id asc
           """)
    List<RakireRoom> agendaFirst(@Param("statuts") Collection<RakireRoomStatus> statuts, Pageable page);

    @Query("""
           select r from RakireRoom r
           where r.status in :statuts
             and (r.scheduledAt > :apresDate or (r.scheduledAt = :apresDate and r.id > :apresId))
           order by r.scheduledAt asc, r.id asc
           """)
    List<RakireRoom> agendaAfter(@Param("statuts") Collection<RakireRoomStatus> statuts,
                                 @Param("apresDate") Instant apresDate,
                                 @Param("apresId") UUID apresId, Pageable page);

    /** La file des modérateurs : salons acceptés, sans modérateur, par horaire. */
    @Query("""
           select r from RakireRoom r
           where r.status = :accepte and r.moderator is null
           order by r.scheduledAt asc, r.id asc
           """)
    List<RakireRoom> sansModerateur(@Param("accepte") RakireRoomStatus accepte, Pageable page);

    List<RakireRoom> findByAllianceIdAndStatusIn(Integer allianceId, Collection<RakireRoomStatus> statuts);

    /** Invitations restées sans réponse : expirées d'un coup, sans les charger. */
    @Modifying
    @Query("""
           update RakireRoom r set r.status = :expire
           where r.status = :propose and r.invitationExpiresAt <= :maintenant
           """)
    int expirerLesInvitations(@Param("expire") RakireRoomStatus expire,
                              @Param("propose") RakireRoomStatus propose,
                              @Param("maintenant") Instant maintenant);

    /** Salons acceptés jamais ouverts, dont l'horaire est dépassé depuis avant {@code limite}. */
    @Modifying
    @Query("""
           update RakireRoom r set r.status = :expire
           where r.status = :accepte and r.scheduledAt <= :limite
           """)
    int abandonnerLesNonOuverts(@Param("expire") RakireRoomStatus expire,
                                @Param("accepte") RakireRoomStatus accepte,
                                @Param("limite") Instant limite);
}
