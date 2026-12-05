package com.rakire.graphql;

import com.rakire.domain.rakire.RakireAlliance;
import com.rakire.domain.rakire.RakireDuel;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.service.RakireService;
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
 * Duels rakiré.
 *
 * <p>Les lectures sont publiques : un duel est fait pour être regardé. Défier, accepter,
 * refuser et voter demandent un compte.
 */
@Controller
public class RakireController {

    private static final int MAX_PAGE = 50;

    private final RakireService rakire;

    public RakireController(RakireService rakire) {
        this.rakire = rakire;
    }

    public record DuelPage(List<RakireDuel> items, String nextCursor, boolean hasMore) {}

    /** Public : le catalogue des alliances reconnues n'est pas un secret. */
    @QueryMapping
    public List<RakireAlliance> rakireAlliances() {
        return rakire.alliancesReconnues();
    }

    /** Public. */
    @QueryMapping
    public RakireDuel rakireDuel(@Argument UUID id) {
        return rakire.parId(id);
    }

    @QueryMapping
    @PreAuthorize("isAuthenticated()")
    public List<RakireDuel> myDuelInvitations(@AuthenticationPrincipal Jwt jwt) {
        return rakire.mesInvitations(moi(jwt));
    }

    /** Public. */
    @QueryMapping
    public DuelPage activeDuels(@Argument Integer first, @Argument String after) {
        RakireService.DuelCursor curseur = null;
        if (after != null) {
            String[] parties = Cursors.decode(after, 2);
            curseur = new RakireService.DuelCursor(Instant.parse(parties[0]),
                    UUID.fromString(parties[1]));
        }
        RakireService.Page page = rakire.duelsEnCours(curseur, taille(first));
        return new DuelPage(page.items(), page.nextCursor(), page.hasMore());
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public RakireDuel challengeRakire(@Argument UUID opponentId, @Argument Integer allianceId,
                                      @Argument UUID challengeVideoId,
                                      @AuthenticationPrincipal Jwt jwt) {
        return rakire.defier(moi(jwt), opponentId, allianceId, challengeVideoId);
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public RakireDuel acceptRakire(@Argument UUID duelId, @Argument UUID responseVideoId,
                                   @AuthenticationPrincipal Jwt jwt) {
        return rakire.accepter(moi(jwt), duelId, responseVideoId);
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public RakireDuel declineRakire(@Argument UUID duelId, @AuthenticationPrincipal Jwt jwt) {
        return rakire.refuser(moi(jwt), duelId);
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public RakireDuel voteRakire(@Argument UUID duelId, @Argument UUID forUserId,
                                 @AuthenticationPrincipal Jwt jwt) {
        return rakire.voter(moi(jwt), duelId, forUserId);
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
