package com.rakire.graphql;

import com.rakire.domain.enums.RemixType;
import com.rakire.domain.enums.VideoVisibility;
import com.rakire.domain.video.Video;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.service.VideoService;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Controller;

import java.util.List;
import java.util.UUID;

/** Requêtes et mutations du module vidéo. */
@Controller
public class VideoController {

    public record CreateVideoInput(String objectKey, String caption, VideoVisibility visibility,
                                   String language, String soundId, Integer soundStartMs,
                                   String parentVideoId, RemixType remix, String eventId,
                                   List<String> hashtags) {}

    public record UpdateVideoInput(String caption, VideoVisibility visibility, List<String> hashtags) {}

    private final VideoService videos;

    public VideoController(VideoService videos) {
        this.videos = videos;
    }

    /**
     * Public : une vidéo publiée et publique est lisible sans compte. Les vidéos privées, en
     * cours de traitement ou retirées ne sont renvoyées qu'à leur auteur ; pour les autres,
     * la réponse est {@code null}, indiscernable d'un identifiant inexistant.
     */
    @QueryMapping
    public Video video(@Argument String id, @AuthenticationPrincipal Jwt jwt) {
        return videos.lisiblePar(lecteur(jwt), uuid(id));
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public Video createVideo(@Argument CreateVideoInput input, @AuthenticationPrincipal Jwt jwt) {
        return videos.create(moi(jwt), input.objectKey(), input.caption(), input.visibility(),
                input.language(), uuidOuNull(input.soundId()), input.soundStartMs(),
                uuidOuNull(input.parentVideoId()), input.remix(), uuidOuNull(input.eventId()),
                input.hashtags());
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public Video updateVideo(@Argument String id, @Argument UpdateVideoInput input,
                             @AuthenticationPrincipal Jwt jwt) {
        return videos.update(moi(jwt), uuid(id), input.caption(), input.visibility(), input.hashtags());
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public boolean deleteVideo(@Argument String id, @AuthenticationPrincipal Jwt jwt) {
        return videos.delete(moi(jwt), uuid(id));
    }

    private static UUID moi(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }

    private static UUID lecteur(Jwt jwt) {
        return jwt == null ? null : UUID.fromString(jwt.getSubject());
    }

    private static UUID uuidOuNull(String value) {
        return value == null ? null : uuid(value);
    }

    private static UUID uuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new ApiException(ErrorCode.VALIDATION, "Identifiant invalide");
        }
    }
}
