package com.rakire.graphql;

import com.rakire.domain.video.Comment;
import com.rakire.domain.video.Video;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.media.MediaProperties;
import com.rakire.service.InteractionService;
import com.rakire.service.ViewEventRecorder;
import com.rakire.service.ViewService;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.ContextValue;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Controller;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Likes, commentaires, partages et visionnages. */
@Controller
public class InteractionController {

    /** Correspond à l'input GraphQL ViewEventInput. */
    public record ViewEventInput(String videoId, Integer watchMs, Boolean completed,
                                 Boolean offline, Instant watchedAt) {}

    private final InteractionService interactions;
    private final ViewService views;
    private final MediaProperties mediaProperties;

    public InteractionController(InteractionService interactions, ViewService views,
                                 MediaProperties mediaProperties) {
        this.interactions = interactions;
        this.views = views;
        this.mediaProperties = mediaProperties;
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public Video likeVideo(@Argument String id, @AuthenticationPrincipal Jwt jwt) {
        return interactions.like(moi(jwt), uuid(id));
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public Video unlikeVideo(@Argument String id, @AuthenticationPrincipal Jwt jwt) {
        return interactions.unlike(moi(jwt), uuid(id));
    }

    /** Renvoie le lien public à partager, et compte le partage. */
    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public String shareVideo(@Argument String id, @AuthenticationPrincipal Jwt jwt) {
        return interactions.share(moi(jwt), uuid(id), mediaProperties.baseUrl());
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public Comment addComment(@Argument String videoId, @Argument String content,
                              @Argument String parentId, @AuthenticationPrincipal Jwt jwt) {
        return interactions.addComment(moi(jwt), uuid(videoId), content,
                parentId == null ? null : uuid(parentId));
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public boolean deleteComment(@Argument String id, @AuthenticationPrincipal Jwt jwt) {
        return interactions.deleteComment(moi(jwt), uuid(id));
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public Comment likeComment(@Argument String id, @AuthenticationPrincipal Jwt jwt) {
        return interactions.likeComment(moi(jwt), uuid(id));
    }

    /**
     * Public : un visiteur anonyme compte aussi. C'est pourquoi la limitation se fait par
     * adresse, et non par compte.
     */
    @MutationMapping
    public boolean recordViews(@Argument List<ViewEventInput> events,
                               @AuthenticationPrincipal Jwt jwt,
                               @ContextValue(name = RequestContextInterceptor.CLIENT_IP,
                                       required = false) String clientIp) {
        List<ViewEventRecorder.ViewEvent> bruts = events == null ? List.of() : events.stream()
                .map(e -> new ViewEventRecorder.ViewEvent(
                        e.videoId() == null ? null : uuid(e.videoId()),
                        null,                                    // rempli par le service
                        e.watchMs() == null ? 0 : e.watchMs(),
                        Boolean.TRUE.equals(e.completed()),
                        Boolean.TRUE.equals(e.offline()),
                        e.watchedAt()))
                .toList();

        return views.record(bruts, jwt == null ? null : moi(jwt), clientIp);
    }

    private static UUID moi(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }

    private static UUID uuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new ApiException(ErrorCode.VALIDATION, "Identifiant invalide");
        }
    }
}
