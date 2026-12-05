package com.rakire.repository;

import com.rakire.domain.enums.TicketStatus;
import com.rakire.domain.event.Ticket;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TicketRepository extends JpaRepository<Ticket, UUID> {

    /** Le code est unique et non devinable : c'est lui que porte le QR. */
    Optional<Ticket> findByCode(String code);

    List<Ticket> findByBuyerIdOrderByCreatedAtDesc(UUID buyerId);

    /**
     * Invalide en bloc les billets encore valables d'un événement annulé.
     *
     * <p>Les statuts sont liés en paramètres, jamais écrits dans la requête : un littéral
     * d'enum est rendu sous une forme que PostgreSQL ne reconnaît pas pour un ENUM natif
     * (R19).
     */
    /**
     * Paiements à rembourser pour un événement annulé, une fois chacun.
     *
     * <p>Groupé par paiement et non par billet : un acheteur qui a pris trois places a payé
     * une fois, et doit être remboursé une fois. Rembourser par billet le paierait trois
     * fois.
     */
    @Query("""
           select distinct t.payment from Ticket t
           where t.status = :valable
             and t.payment.status = :confirme
             and t.ticketType.id in (select tt.id from TicketType tt where tt.event.id = :eventId)
           """)
    List<com.rakire.domain.monetization.Payment> paiementsARembourser(
            @Param("eventId") UUID eventId,
            @Param("valable") TicketStatus valable,
            @Param("confirme") com.rakire.domain.enums.PaymentStatus confirme);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
           update Ticket t set t.status = :annule
           where t.status = :valable
             and t.ticketType.id in (select tt.id from TicketType tt where tt.event.id = :eventId)
           """)
    int annulerPourEvenement(@Param("eventId") UUID eventId,
                             @Param("annule") TicketStatus annule,
                             @Param("valable") TicketStatus valable);
}
