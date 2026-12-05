package com.rakire.graphql;

import com.rakire.repository.VideoHashtagRepository;
import com.rakire.repository.VideoLikeRepository;
import com.rakire.repository.VideoRenditionRepository;
import com.rakire.repository.VideoSubtitleRepository;
import com.rakire.domain.video.VideoRendition;
import com.rakire.domain.video.VideoSubtitle;
import org.springframework.context.annotation.Configuration;
import org.springframework.graphql.execution.BatchLoaderRegistry;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Chargement par lots des champs du type Video.
 *
 * <p>Même règle que pour les utilisateurs : le nombre de requêtes d'une page ne doit pas
 * dépendre du nombre de vidéos qu'elle contient (R6). Sur un fil de dix vidéos, résoudre
 * {@code likedByMe}, {@code hashtags}, {@code renditions} et {@code subtitles} une par une
 * coûterait quarante requêtes.
 */
@Configuration
public class VideoLoaderConfig {

    public static final String LIKES = "videoLikedByMe";
    public static final String HASHTAGS = "videoHashtags";
    public static final String RENDITIONS = "videoRenditions";
    public static final String SUBTITLES = "videoSubtitles";

    /** Clé : le spectateur et la vidéo. Le spectateur est constant sur une requête. */
    public record LikeKey(UUID viewerId, UUID videoId) {}

    public VideoLoaderConfig(BatchLoaderRegistry registry,
                             VideoLikeRepository likes,
                             VideoHashtagRepository videoHashtags,
                             VideoRenditionRepository renditions,
                             VideoSubtitleRepository subtitles) {

        registry.forTypePair(LikeKey.class, Boolean.class)
                .withName(LIKES)
                .registerMappedBatchLoader((cles, env) -> Mono.fromCallable(() -> chargerLikes(cles, likes)));

        registry.forTypePair(UUID.class, List.class)
                .withName(HASHTAGS)
                .registerMappedBatchLoader((ids, env) ->
                        Mono.fromCallable(() -> chargerHashtags(ids, videoHashtags)));

        registry.forTypePair(UUID.class, List.class)
                .withName(RENDITIONS)
                .registerMappedBatchLoader((ids, env) ->
                        Mono.fromCallable(() -> grouper(renditions.findByVideoIds(ids),
                                r -> ((VideoRendition) r).getId().getVideoId(), ids)));

        registry.forTypePair(UUID.class, List.class)
                .withName(SUBTITLES)
                .registerMappedBatchLoader((ids, env) ->
                        Mono.fromCallable(() -> grouper(subtitles.findByVideoIds(ids),
                                s -> ((VideoSubtitle) s).getId().getVideoId(), ids)));
    }

    private static Map<LikeKey, Boolean> chargerLikes(Set<LikeKey> cles, VideoLikeRepository likes) {
        Map<LikeKey, Boolean> resultat = new HashMap<>();
        Map<UUID, Set<UUID>> videosParSpectateur = new LinkedHashMap<>();

        for (LikeKey cle : cles) {
            if (cle.viewerId() == null) {
                resultat.put(cle, false);   // un visiteur anonyme n'a rien aimé
            } else {
                videosParSpectateur.computeIfAbsent(cle.viewerId(), k -> new HashSet<>()).add(cle.videoId());
            }
        }
        videosParSpectateur.forEach((spectateur, videoIds) -> {
            Set<UUID> aimees = new HashSet<>(likes.findLikedAmong(spectateur, videoIds));
            videoIds.forEach(id -> resultat.put(new LikeKey(spectateur, id), aimees.contains(id)));
        });
        return resultat;
    }

    private static Map<UUID, List> chargerHashtags(Set<UUID> ids, VideoHashtagRepository repo) {
        Map<UUID, List> parVideo = new HashMap<>();
        ids.forEach(id -> parVideo.put(id, new ArrayList<String>()));
        for (Object[] ligne : repo.findTagsFor(ids)) {
            @SuppressWarnings("unchecked")
            List<String> tags = parVideo.get((UUID) ligne[0]);
            if (tags != null) {
                tags.add((String) ligne[1]);
            }
        }
        return parVideo;
    }

    /** Regroupe des lignes par vidéo, en garantissant une entrée même vide pour chaque clé. */
    private static <T> Map<UUID, List> grouper(List<T> lignes,
                                               java.util.function.Function<T, UUID> cle,
                                               Set<UUID> ids) {
        Map<UUID, List> parVideo = new HashMap<>();
        ids.forEach(id -> parVideo.put(id, new ArrayList<T>()));
        for (T ligne : lignes) {
            @SuppressWarnings("unchecked")
            List<T> liste = parVideo.get(cle.apply(ligne));
            if (liste != null) {
                liste.add(ligne);
            }
        }
        return parVideo;
    }
}
