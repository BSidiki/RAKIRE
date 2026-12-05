package com.rakire.graphql;

import com.rakire.domain.event.Event;
import com.rakire.domain.event.Ticket;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.service.EventService;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Controller;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Événements et billetterie.
 *
 * <p>Les lectures d'événements sont publiques — une affiche est faite pour être vue. Les
 * billets, eux, ne regardent que leur acheteur et l'organisateur qui contrôle l'entrée.
 */
@Controller
public class EventController {

    private static final int MAX_PAGE = 50;

    private final EventService evenements;

    public EventController(EventService evenements) {
        this.evenements = evenements;
    }

    public record EventPage(List<Event> items, String nextCursor, boolean hasMore) {}

    public record TicketTypeInput(String name, long priceXof, int quantity) {}

    public record CreateEventInput(String title, String description, String venue, Integer cityId,
                                   Instant startsAt, Instant endsAt, String coverKey,
                                   List<TicketTypeInput> ticketTypes) {}

    /** Public. */
    @QueryMapping
    public EventPage events(@Argument Integer cityId, @Argument Integer first,
                            @Argument String after) {
        Instant apresDate = null;
        UUID apresId = null;
        if (after != null) {
            String[] parties = Cursors.decode(after, 2);
            apresDate = Instant.parse(parties[0]);
            apresId = UUID.fromString(parties[1]);
        }
        EventService.Page page = evenements.aVenir(cityId, apresDate, apresId, taille(first));
        return new EventPage(page.items(), page.nextCursor(), page.hasMore());
    }

    /** Public, sauf les brouillons, visibles de leur seul organisateur. */
    @QueryMapping
    public Event event(@Argument UUID id, @AuthenticationPrincipal Jwt jwt) {
        return evenements.parId(id, jwt == null ? null : moi(jwt));
    }

    @QueryMapping
    @PreAuthorize("isAuthenticated()")
    public EventPage myEvents(@Argument Integer first, @Argument String after,
                              @AuthenticationPrincipal Jwt jwt) {
        Instant apresDate = null;
        UUID apresId = null;
        if (after != null) {
            String[] parties = Cursors.decode(after, 2);
            apresDate = Instant.parse(parties[0]);
            apresId = UUID.fromString(parties[1]);
        }
        EventService.Page page = evenements.mesEvenements(moi(jwt), apresDate, apresId,
                taille(first));
        return new EventPage(page.items(), page.nextCursor(), page.hasMore());
    }

    @QueryMapping
    @PreAuthorize("isAuthenticated()")
    public List<Ticket> myTickets(@AuthenticationPrincipal Jwt jwt) {
        return evenements.mesBillets(moi(jwt));
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public Event createEvent(@Argument CreateEventInput input, @AuthenticationPrincipal Jwt jwt) {
        return evenements.creer(moi(jwt), input.title(), input.description(), input.venue(),
                input.cityId(), input.startsAt(), input.endsAt(), input.coverKey(),
                input.ticketTypes().stream()
                        .map(t -> new EventService.TarifDemande(t.name(), t.priceXof(), t.quantity()))
                        .toList());
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public Event publishEvent(@Argument UUID id, @AuthenticationPrincipal Jwt jwt) {
        return evenements.publier(moi(jwt), id);
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public Event cancelEvent(@Argument UUID id, @AuthenticationPrincipal Jwt jwt) {
        return evenements.annuler(moi(jwt), id);
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public Ticket validateTicket(@Argument String code, @AuthenticationPrincipal Jwt jwt) {
        return evenements.valider(moi(jwt), code);
    }

    private static int taille(Integer first) {
        if (first == null) {
            return 20;
        }
        if (first <= 0) {
            throw new ApiException(ErrorCode.VALIDATION, "Le nombre d'éléments demandé doit être positif");
        }
        return Math.min(first, MAX_PAGE);
    }

    private static UUID moi(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
