package com.rakire.repository;

import com.rakire.domain.monetization.Payment;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    Optional<Payment> findByExternalRef(String externalRef);

    /**
     * Le paiement désigné par la référence de l'opérateur, verrouillé.
     *
     * <p>Le verrou est indispensable : un opérateur rejoue ses callbacks, parfois en
     * parallèle. Sans lui, deux rappels simultanés liraient tous deux un paiement « en
     * attente » et crédiraient deux fois le même achat.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.externalRef = :externalRef")
    Optional<Payment> findForUpdateByExternalRef(@Param("externalRef") String externalRef);

    /** Paiements restés en attente au-delà du délai, les plus anciens d'abord. */
    @Query("""
           select p from Payment p
           where p.status = :statut and p.createdAt < :limite
           order by p.createdAt asc
           """)
    java.util.List<Payment> enAttenteAvant(@Param("statut") com.rakire.domain.enums.PaymentStatus statut,
                                           @Param("limite") java.time.Instant limite,
                                           org.springframework.data.domain.Pageable page);

    /** Verrouille le paiement pendant le traitement du callback opérateur (idempotence). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.id = :id")
    Optional<Payment> findForUpdate(@Param("id") UUID id);
}
