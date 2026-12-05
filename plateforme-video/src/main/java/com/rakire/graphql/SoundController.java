package com.rakire.graphql;

import com.rakire.domain.sound.Sound;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.service.SoundService;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Controller;

import java.util.List;
import java.util.UUID;

/** Sons réutilisables. Les lectures sont publiques, le renommage est réservé au propriétaire. */
@Controller
public class SoundController {

    private static final int MAX_PAGE = 50;

    private final SoundService sounds;

    public SoundController(SoundService sounds) {
        this.sounds = sounds;
    }

    public record SoundPage(List<Sound> items, String nextCursor, boolean hasMore) {}

    /** Public. */
    @QueryMapping
    public SoundPage trendingSounds(@Argument Integer first, @Argument String after) {
        return page(sounds.tendances(curseur(after), taille(first)));
    }

    /** Public. */
    @QueryMapping
    public Sound sound(@Argument UUID id) {
        return sounds.parId(id);
    }

    /** Public. */
    @QueryMapping
    public SoundPage searchSounds(@Argument String query, @Argument Integer first,
                                  @Argument String after) {
        return page(sounds.rechercher(query, curseur(after), taille(first)));
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public Sound renameSound(@Argument UUID id, @Argument String title,
                             @AuthenticationPrincipal Jwt jwt) {
        return sounds.renommer(UUID.fromString(jwt.getSubject()), id, title);
    }

    private static SoundService.UseCursor curseur(String after) {
        if (after == null) {
            return null;
        }
        String[] parties = Cursors.decode(after, 2);
        return new SoundService.UseCursor(Integer.parseInt(parties[0]), UUID.fromString(parties[1]));
    }

    private static SoundPage page(SoundService.Page page) {
        return new SoundPage(page.items(), page.nextCursor(), page.hasMore());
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
}
