package com.rakire.graphql;

import com.rakire.domain.rakire.RakireAlliance;
import com.rakire.domain.rakire.RakireRoom;
import com.rakire.domain.user.User;
import com.rakire.service.RakireRoomService;
import org.dataloader.DataLoader;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Controller;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Salons rakiré. Les lectures de l'agenda sont publiques ; tout le reste demande un compte,
 * et les gestes de modération un modérateur — revérifié en base par le service.
 */
@Controller
public class RakireRoomController {

    private static final int MAX_PAGE = 50;

    private final RakireRoomService salons;

    public RakireRoomController(RakireRoomService salons) {
        this.salons = salons;
    }

    public record RakireRoomPage(List<RakireRoom> items, String nextCursor, boolean hasMore) {}

    public record RakireRoomAccess(String url, String token, String role) {}

    public record ProposeRakireRoomInput(UUID inviteeId, Integer allianceId, String title,
                                         Instant scheduledAt) {}

    // ------------------------------------------------------------------ lectures

    /** Public. */
    @QueryMapping
    public RakireRoomPage rakireRooms(@Argument Integer first, @Argument String after) {
        Instant apresDate = null;
        UUID apresId = null;
        if (after != null) {
            String[] parties = Cursors.decode(after, 2);
            apresDate = Instant.parse(parties[0]);
            apresId = UUID.fromString(parties[1]);
        }
        RakireRoomService.Page page = salons.agenda(apresDate, apresId, taille(first));
        return new RakireRoomPage(page.items(), page.nextCursor(), page.hasMore());
    }

    /** Public. */
    @QueryMapping
    public RakireRoom rakireRoom(@Argument UUID id) {
        return salons.parId(id);
    }

    @QueryMapping
    @PreAuthorize("isAuthenticated()")
    public List<RakireRoom> myRakireRooms(@AuthenticationPrincipal Jwt jwt) {
        return salons.mesSalons(moi(jwt));
    }

    @QueryMapping
    @PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
    public List<RakireRoom> rakireRoomsNeedingModerator(@Argument Integer first,
                                                        @AuthenticationPrincipal Jwt jwt) {
        return salons.fileDesModerateurs(moi(jwt), taille(first));
    }

    // ------------------------------------------------------------------ gestes

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public RakireRoom proposeRakireRoom(@Argument ProposeRakireRoomInput input,
                                        @AuthenticationPrincipal Jwt jwt) {
        return salons.proposer(moi(jwt), input.inviteeId(), input.allianceId(), input.title(),
                input.scheduledAt());
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public RakireRoom acceptRakireRoom(@Argument UUID id, @AuthenticationPrincipal Jwt jwt) {
        return salons.accepter(moi(jwt), id);
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public RakireRoom declineRakireRoom(@Argument UUID id, @AuthenticationPrincipal Jwt jwt) {
        return salons.refuser(moi(jwt), id);
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public RakireRoom cancelRakireRoom(@Argument UUID id, @AuthenticationPrincipal Jwt jwt) {
        return salons.annuler(moi(jwt), id);
    }

    @MutationMapping
    @PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
    public RakireRoom claimRakireRoom(@Argument UUID id, @AuthenticationPrincipal Jwt jwt) {
        return salons.prendreEnCharge(moi(jwt), id);
    }

    @MutationMapping
    @PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
    public RakireRoom openRakireRoom(@Argument UUID id, @AuthenticationPrincipal Jwt jwt) {
        return salons.ouvrir(moi(jwt), id);
    }

    @MutationMapping
    @PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
    public RakireRoom closeRakireRoom(@Argument UUID id, @AuthenticationPrincipal Jwt jwt) {
        return salons.clore(moi(jwt), id);
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public RakireRoomAccess joinRakireRoom(@Argument UUID id, @AuthenticationPrincipal Jwt jwt) {
        RakireRoomService.Acces acces = salons.rejoindre(moi(jwt), id);
        return new RakireRoomAccess(acces.url(), acces.jeton(), acces.role().name());
    }

    // ------------------------------------------------------------------ relations

    @SchemaMapping(typeName = "RakireRoom", field = "alliance")
    public CompletableFuture<RakireAlliance> alliance(RakireRoom salon,
                                                      DataLoader<Integer, RakireAlliance> alliancesById) {
        return alliancesById.load(salon.getAlliance().getId());
    }

    @SchemaMapping(typeName = "RakireRoom", field = "proposer")
    public CompletableFuture<User> proposer(RakireRoom salon, DataLoader<UUID, User> usersById) {
        return usersById.load(salon.getProposer().getId());
    }

    @SchemaMapping(typeName = "RakireRoom", field = "invitee")
    public CompletableFuture<User> invitee(RakireRoom salon, DataLoader<UUID, User> usersById) {
        return usersById.load(salon.getInvitee().getId());
    }

    @SchemaMapping(typeName = "RakireRoom", field = "moderator")
    public CompletableFuture<User> moderator(RakireRoom salon, DataLoader<UUID, User> usersById) {
        return salon.getModerator() == null
                ? CompletableFuture.completedFuture(null)
                : usersById.load(salon.getModerator().getId());
    }

    private static int taille(Integer first) {
        return first == null || first <= 0 ? 20 : Math.min(first, MAX_PAGE);
    }

    private static UUID moi(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
