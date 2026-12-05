package com.rakire.graphql;

import com.rakire.domain.live.LiveStream;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.service.LiveActivity;
import com.rakire.service.LiveService;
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

/** Directs. Les lectures sont publiques ; diffuser et modérer demandent un compte. */
@Controller
public class LiveController {

    private static final int MAX_PAGE = 50;

    private final LiveService lives;

    public LiveController(LiveService lives) {
        this.lives = lives;
    }

    public record LivePage(List<LiveStream> items, String nextCursor, boolean hasMore) {}

    /** La clé de diffusion n'apparaît que dans cette réponse, une seule fois. */
    public record CreateLivePayload(LiveStream live, String ingestUrl, String streamKey) {}

    /** Public. */
    @QueryMapping
    public LivePage liveNow(@Argument Integer first, @Argument String after) {
        Instant apresDate = null;
        UUID apresId = null;
        if (after != null) {
            String[] parties = Cursors.decode(after, 2);
            apresDate = Instant.parse(parties[0]);
            apresId = UUID.fromString(parties[1]);
        }
        LiveService.Page page = lives.enCours(apresDate, apresId, taille(first));
        return new LivePage(page.items(), page.nextCursor(), page.hasMore());
    }

    /** Public. */
    @QueryMapping
    public LiveStream live(@Argument UUID id) {
        return lives.parId(id);
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public CreateLivePayload createLive(@Argument String title, @Argument Instant scheduledAt,
                                        @Argument UUID rakireDuelId,
                                        @AuthenticationPrincipal Jwt jwt) {
        LiveService.Ouverture ouverture = lives.ouvrir(moi(jwt), title, scheduledAt, rakireDuelId);
        return new CreateLivePayload(ouverture.live(), ouverture.ingestUrl(), ouverture.streamKey());
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public LiveStream endLive(@Argument UUID id, @AuthenticationPrincipal Jwt jwt) {
        return lives.terminer(moi(jwt), id);
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public LiveActivity sendLiveMessage(@Argument UUID liveId, @Argument String content,
                                        @AuthenticationPrincipal Jwt jwt) {
        return lives.ecrireAuChat(moi(jwt), liveId, content);
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public boolean banFromLive(@Argument UUID liveId, @Argument UUID userId,
                               @AuthenticationPrincipal Jwt jwt) {
        return lives.bannir(moi(jwt), liveId, userId);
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
