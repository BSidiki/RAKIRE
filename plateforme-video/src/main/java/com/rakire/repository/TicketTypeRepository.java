package com.rakire.repository;

import com.rakire.domain.event.TicketType;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface TicketTypeRepository extends JpaRepository<TicketType, Integer> {

    /**
     * Le tarif, verrouillé, le temps de réserver des places.
     *
     * <p>Deux achats simultanés sur la dernière place s'ordonnent alors, et le second est
     * refusé <strong>avant</strong> tout prélèvement. Sans verrou, les deux passeraient le
     * contrôle de disponibilité et l'un des deux acheteurs paierait pour rien.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from TicketType t where t.id = :id")
    java.util.Optional<TicketType> findForUpdate(@Param("id") Integer id);

    /** Tarifs d'un événement, du moins cher au plus cher. */
    List<TicketType> findByEventIdOrderByPriceXofAsc(UUID eventId);

    /**
     * Tarifs de plusieurs événements, pour une page entière.
     *
     * <p>Résolus événement par événement, ils ajouteraient une requête par ligne (R6).
     */
    @Query("select t from TicketType t where t.event.id in :eventIds order by t.priceXof asc")
    List<TicketType> findByEventIds(@Param("eventIds") Collection<UUID> eventIds);
}
