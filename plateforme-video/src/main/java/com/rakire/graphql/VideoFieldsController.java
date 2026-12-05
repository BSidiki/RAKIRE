package com.rakire.graphql;

import com.rakire.domain.enums.SubtitleSource;
import com.rakire.domain.enums.VideoQuality;
import com.rakire.domain.enums.VideoRejectionReason;
import com.rakire.domain.video.Video;
import com.rakire.domain.video.VideoRendition;
import com.rakire.domain.video.VideoSubtitle;
import com.rakire.media.PlaybackUrls;
import org.dataloader.DataLoader;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Controller;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Champs calculés du type Video.
 *
 * <p>Tout ce qui dépend du spectateur ou d'une table liée passe par un {@code DataLoader},
 * conformément à la règle du CLAUDE.md : une page de dix vidéos doit coûter le même nombre
 * de requêtes qu'une page de deux (R6).
 */
@Controller
public class VideoFieldsController {

    /** Type GraphQL VideoRendition. */
    public record RenditionView(VideoQuality quality, String url, int bitrateKbps, Long sizeBytes) {}

    /** Type GraphQL Subtitle. */
    public record SubtitleView(String language, String url, SubtitleSource source) {}

    private final PlaybackUrls playbackUrls;

    public VideoFieldsController(PlaybackUrls playbackUrls) {
        this.playbackUrls = playbackUrls;
    }


    @SchemaMapping(typeName = "Video", field = "thumbnailUrl")
    public String thumbnailUrl(Video video) {
        return playbackUrls.miniature(video.getVisibility(), video.getThumbnailKey());
    }

    /**
     * Playlist HLS maître. Nulle tant que le transcodage n'a pas produit de qualité : le
     * schéma le prévoit, et une URL pointant vers un fichier inexistant serait pire.
     */
    @SchemaMapping(typeName = "Video", field = "playbackUrl")
    public CompletableFuture<String> playbackUrl(Video video, DataLoader<UUID, List> videoRenditions) {
        return videoRenditions.load(video.getId()).thenApply(lignes -> {
            @SuppressWarnings("unchecked")
            List<VideoRendition> qualites = lignes;
            return qualites.isEmpty()
                    ? null
                    : playbackUrls.lecture(video.getVisibility(), qualites.get(0).getPlaylistKey());
        });
    }

    @SchemaMapping(typeName = "Video", field = "renditions")
    public CompletableFuture<List<RenditionView>> renditions(Video video,
                                                             DataLoader<UUID, List> videoRenditions) {
        return videoRenditions.load(video.getId()).thenApply(lignes -> {
            @SuppressWarnings("unchecked")
            List<VideoRendition> qualites = lignes;
            return qualites.stream()
                    .map(r -> new RenditionView(r.getId().getQuality(),
                            playbackUrls.lecture(video.getVisibility(), r.getPlaylistKey()),
                            r.getBitrateKbps(), r.getSizeBytes()))
                    .toList();
        });
    }

    @SchemaMapping(typeName = "Video", field = "subtitles")
    public CompletableFuture<List<SubtitleView>> subtitles(Video video,
                                                           DataLoader<UUID, List> videoSubtitles) {
        return videoSubtitles.load(video.getId()).thenApply(lignes -> {
            @SuppressWarnings("unchecked")
            List<VideoSubtitle> sousTitres = lignes;
            return sousTitres.stream()
                    .map(s -> new SubtitleView(s.getId().getLanguage(),
                            playbackUrls.lecture(video.getVisibility(), s.getVttKey()),
                            s.getSource()))
                    .toList();
        });
    }

    @SchemaMapping(typeName = "Video", field = "hashtags")
    public CompletableFuture<List<String>> hashtags(Video video, DataLoader<UUID, List> videoHashtags) {
        return videoHashtags.load(video.getId()).thenApply(lignes -> {
            @SuppressWarnings("unchecked")
            List<String> tags = lignes;
            return tags;
        });
    }

    /**
     * Motif d'un refus technique, pour l'auteur seul. Lire l'identifiant de l'auteur sur le
     * mandataire ne le charge pas : aucune requête de plus par vidéo.
     */
    @SchemaMapping(typeName = "Video", field = "rejectionReason")
    public VideoRejectionReason rejectionReason(Video video, @AuthenticationPrincipal Jwt jwt) {
        if (jwt == null || !video.getAuthor().getId().equals(UUID.fromString(jwt.getSubject()))) {
            return null;
        }
        return video.getRejectionReason();
    }

    @SchemaMapping(typeName = "Video", field = "likedByMe")
    public CompletableFuture<Boolean> likedByMe(Video video, @AuthenticationPrincipal Jwt jwt,
                                                DataLoader<VideoLoaderConfig.LikeKey, Boolean> videoLikedByMe) {
        UUID moi = jwt == null ? null : UUID.fromString(jwt.getSubject());
        if (moi == null) {
            return CompletableFuture.completedFuture(false);
        }
        return videoLikedByMe.load(new VideoLoaderConfig.LikeKey(moi, video.getId()));
    }
}
