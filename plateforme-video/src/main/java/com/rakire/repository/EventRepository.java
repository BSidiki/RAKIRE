package com.rakire.repository;

import com.rakire.domain.enums.EventStatus;
import com.rakire.domain.event.Event;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface EventRepository extends JpaRepository<Event, UUID> {

    /**
     * Événements à venir d'une ville, le plus proche d'abord.
     *
     * <p>Seuls les publiés : un brouillon appartient à son organisateur. Seuls les futurs :
     * une affiche d'événement passé n'intéresse personne. L'index partiel
     * {@code idx_events_city_date} porte le tri.
     *
     * <p>Première page et page suivante séparées : un curseur absent laisse PostgreSQL sans
     * moyen de typer le paramètre (R29).
     */
    @Query("""
           select e from Event e
           where e.city.id = :villeId
             and e.status = :statut
             and e.startsAt >= :maintenant
           order by e.startsAt asc, e.id asc
           """)
    List<Event> aVenirFirst(@Param("villeId") Integer villeId,
                            @Param("statut") EventStatus statut,
                            @Param("maintenant") Instant maintenant,
                            Pageable page);

    /** Page suivante. Voir {@link #aVenirFirst}. */
    @Query("""
           select e from Event e
           where e.city.id = :villeId
             and e.status = :statut
             and e.startsAt >= :maintenant
             and (e.startsAt > :apresDate
                  or (e.startsAt = :apresDate and e.id > :apresId))
           order by e.startsAt asc, e.id asc
           """)
    List<Event> aVenirAfter(@Param("villeId") Integer villeId,
                            @Param("statut") EventStatus statut,
                            @Param("maintenant") Instant maintenant,
                            @Param("apresDate") Instant apresDate,
                            @Param("apresId") UUID apresId,
                            Pageable page);

    /**
     * Les événements d'un organisateur, brouillons compris, le plus récemment créé d'abord.
     *
     * <p>Sans cette liste, un brouillon quitté était perdu : rien ne permettait de le
     * retrouver. Première page et suivante séparées (R29).
     */
    @Query("""
           select e from Event e
           where e.organizer.id = :organisateurId
           order by e.createdAt desc, e.id desc
           """)
    List<Event> organisesFirst(@Param("organisateurId") UUID organisateurId, Pageable page);

    /** Page suivante. Voir {@link #organisesFirst}. */
    @Query("""
           select e from Event e
           where e.organizer.id = :organisateurId
             and (e.createdAt < :apresDate
                  or (e.createdAt = :apresDate and e.id < :apresId))
           order by e.createdAt desc, e.id desc
           """)
    List<Event> organisesAfter(@Param("organisateurId") UUID organisateurId,
                               @Param("apresDate") Instant apresDate,
                               @Param("apresId") UUID apresId,
                               Pageable page);
}
