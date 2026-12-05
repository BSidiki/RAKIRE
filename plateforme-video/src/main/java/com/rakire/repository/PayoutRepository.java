package com.rakire.repository;

import com.rakire.domain.enums.PayoutStatus;
import com.rakire.domain.monetization.Payout;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PayoutRepository extends JpaRepository<Payout, UUID> {

    List<Payout> findByUserIdOrderByCreatedAtDesc(UUID userId);

    /**
     * Le versement, verrouillé.
     *
     * <p>Indispensable avant de l'engager : deux passages du job en parallèle le liraient
     * sinon tous deux « demandé » et verseraient la somme deux fois. Ici, contrairement à
     * un encaissement, l'erreur est irrattrapable.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payout p where p.id = :id")
    Optional<Payout> findForUpdate(@Param("id") UUID id);

    /** Le versement désigné par la référence de l'opérateur, verrouillé. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payout p where p.externalRef = :externalRef")
    Optional<Payout> findForUpdateByExternalRef(@Param("externalRef") String externalRef);

    /** Versements en attente d'être engagés, les plus anciens d'abord. */
    @Query("select p from Payout p where p.status = :statut order by p.createdAt asc")
    List<Payout> aEngager(@Param("statut") PayoutStatus statut, Pageable page);
}
