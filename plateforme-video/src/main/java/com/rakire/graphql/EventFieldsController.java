package com.rakire.graphql;

import com.rakire.domain.common.City;
import com.rakire.domain.enums.VideoStatus;
import com.rakire.domain.enums.VideoVisibility;
import com.rakire.domain.event.Event;
import com.rakire.domain.event.Ticket;
import com.rakire.domain.event.TicketType;
import com.rakire.domain.user.User;
import com.rakire.domain.video.Video;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.media.MediaUrls;
import com.rakire.repository.TicketTypeRepository;
import com.rakire.repository.VideoRepository;
import org.dataloader.DataLoader;
import org.springframework.data.domain.PageRequest;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Champs des types Event, TicketType et Ticket.
 *
 * <p>Les relations sont paresseuses et {@code open-in-view} est désactivé : chacune est
 * rechargée explicitement, par lots quand elle se répète sur une page (R6).
 */
@Controller
public class EventFieldsController {

    private static final int MAX_PAGE = 50;

    private final MediaUrls mediaUrls;
    private final TicketTypeRepository ticketTypes;
    private final VideoRepository videos;

    public EventFieldsController(MediaUrls mediaUrls, TicketTypeRepository ticketTypes,
                                 VideoRepository videos) {
        this.mediaUrls = mediaUrls;
        this.ticketTypes = ticketTypes;
        this.videos = videos;
    }

    // ---------------------------------------------------------------- Event

    @SchemaMapping(typeName = "Event", field = "organizer")
    public CompletableFuture<User> organizer(Event event, DataLoader<UUID, User> usersById) {
        return usersById.load(event.getOrganizer().getId());
    }

    @SchemaMapping(typeName = "Event", field = "city")
    public CompletableFuture<City> city(Event event, DataLoader<Integer, City> userCities) {
        return userCities.load(event.getCity().getId());
    }

    /** L'affiche est publique : un événement publié se montre. */
    @SchemaMapping(typeName = "Event", field = "coverUrl")
    public String coverUrl(Event event) {
        return mediaUrls.url(event.getCoverKey());
    }

    @SchemaMapping(typeName = "Event", field = "ticketTypes")
    @Transactional(readOnly = true)
    public List<TicketType> ticketTypes(Event event) {
        return ticketTypes.findByEventIdOrderByPriceXofAsc(event.getId());
    }

    /** Vidéos publiques faisant la promotion de l'événement. */
    @SchemaMapping(typeName = "Event", field = "videos")
    @Transactional(readOnly = true)
    public VideoPage videos(Event event, @Argument Integer first, @Argument String after) {
        int taille = taille(first);
        PageRequest page = PageRequest.of(0, taille + 1);

        List<Video> trouvees;
        if (after == null) {
            trouvees = videos.byEventFirst(event.getId(), VideoStatus.PUBLISHED,
                    VideoVisibility.PUBLIC, page);
        } else {
            String[] parties = Cursors.decode(after, 2);
            trouvees = videos.byEventAfter(event.getId(), VideoStatus.PUBLISHED,
                    VideoVisibility.PUBLIC, Instant.parse(parties[0]),
                    UUID.fromString(parties[1]), page);
        }

        boolean encore = trouvees.size() > taille;
        List<Video> items = encore ? trouvees.subList(0, taille) : trouvees;
        if (items.isEmpty()) {
            return new VideoPage(List.of(), null, false);
        }
        Video derniere = items.get(items.size() - 1);
        String suivant = encore ? Cursors.encode(derniere.getPublishedAt(), derniere.getId()) : null;
        return new VideoPage(List.copyOf(items), suivant, encore);
    }

    // ---------------------------------------------------------------- TicketType

    /**
     * Places encore disponibles.
     *
     * <p>Calculé et non stocké : {@code quantity} et {@code sold} suffisent, et une
     * troisième colonne à tenir à jour finirait par les contredire.
     */
    @SchemaMapping(typeName = "TicketType", field = "remaining")
    public int remaining(TicketType type) {
        return Math.max(type.getQuantity() - type.getSold(), 0);
    }

    // Ticket.event et Ticket.ticketType : voir RelationBatchController. Ils portaient un
    // @Transactional qui ne les sauvait pas — une transaction neuve ne rattache pas un proxy
    // venu d'une session déjà fermée.

    private static int taille(Integer first) {
        if (first == null) {
            return 20;
        }
        if (first <= 0) {
            throw new ApiException(ErrorCode.VALIDATION, "Le nombre d'éléments demandé doit être positif");
        }
        return Math.min(first, MAX_PAGE);
    }
}
