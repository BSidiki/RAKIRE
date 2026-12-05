package com.rakire.graphql;

import com.rakire.domain.video.Hashtag;
import com.rakire.domain.video.Video;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.service.FeedService;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Controller;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Les fils de lecture. */
@Controller
public class FeedController {

    private static final int MAX_PAGE = 50;

    private final FeedService feeds;

    public FeedController(FeedService feeds) {
        this.feeds = feeds;
    }

    /**
     * Public, et personnalisé si le spectateur est connecté : la ville et les blocages
     * n'ont de sens qu'avec un compte. Un visiteur anonyme voit le même classement, sans
     * bonus local.
     */
    @QueryMapping
    public VideoPage forYouFeed(@Argument Integer first, @Argument String after,
                                @AuthenticationPrincipal Jwt jwt) {
        FeedService.ScoreCursor curseur = null;
        if (after != null) {
            String[] parties = Cursors.decode(after, 2);
            curseur = new FeedService.ScoreCursor(
                    Double.valueOf(parties[0]), UUID.fromString(parties[1]));
        }
        return page(feeds.pourToi(lecteur(jwt), curseur, taille(first)));
    }

    @QueryMapping
    @PreAuthorize("isAuthenticated()")
    public VideoPage followingFeed(@Argument Integer first, @Argument String after,
                                   @AuthenticationPrincipal Jwt jwt) {
        Curseur curseur = Curseur.lire(after);
        return page(feeds.abonnements(moi(jwt), curseur.date(), curseur.id(), taille(first)));
    }

    /** Public. */
    @QueryMapping
    public VideoPage videosByHashtag(@Argument String tag, @Argument Integer first,
                                     @Argument String after) {
        Curseur curseur = Curseur.lire(after);
        return page(feeds.parHashtag(Hashtag.normalize(tag == null ? "" : tag),
                curseur.date(), curseur.id(), taille(first)));
    }

    /**
     * Lot à précharger en Wi-Fi. Renvoie une liste et non une page : c'est un lot complet
     * dimensionné par un budget d'octets, pas quelque chose que l'on parcourt.
     */
    @QueryMapping
    @PreAuthorize("isAuthenticated()")
    public List<Video> offlineBundle(@Argument Long maxSizeBytes, @AuthenticationPrincipal Jwt jwt) {
        if (maxSizeBytes == null || maxSizeBytes <= 0) {
            throw new ApiException(ErrorCode.VALIDATION, "Indiquez un budget d'octets positif");
        }
        return feeds.lotHorsLigne(moi(jwt), maxSizeBytes);
    }

    private record Curseur(Instant date, UUID id) {
        static Curseur lire(String after) {
            if (after == null) {
                return new Curseur(null, null);
            }
            String[] parties = Cursors.decode(after, 2);
            return new Curseur(Instant.parse(parties[0]), UUID.fromString(parties[1]));
        }
    }

    private static VideoPage page(FeedService.Page page) {
        return new VideoPage(page.items(), page.nextCursor(), page.hasMore());
    }

    private static int taille(Integer first) {
        if (first == null) {
            return 10;
        }
        if (first <= 0) {
            throw new ApiException(ErrorCode.VALIDATION, "Le nombre d'éléments demandé doit être positif");
        }
        return Math.min(first, MAX_PAGE);
    }

    private static UUID moi(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }

    private static UUID lecteur(Jwt jwt) {
        return jwt == null ? null : UUID.fromString(jwt.getSubject());
    }
}
