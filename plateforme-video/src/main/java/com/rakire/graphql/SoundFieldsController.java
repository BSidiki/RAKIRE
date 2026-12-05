package com.rakire.graphql;

import com.rakire.domain.enums.VideoStatus;
import com.rakire.domain.enums.VideoVisibility;
import com.rakire.domain.sound.Sound;
import com.rakire.domain.user.User;
import com.rakire.domain.video.Video;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.media.MediaUrls;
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

/** Champs du type Sound qui ne sont pas de simples colonnes. */
@Controller
public class SoundFieldsController {

    private static final int MAX_PAGE = 50;

    private final MediaUrls mediaUrls;
    private final VideoRepository videos;

    public SoundFieldsController(MediaUrls mediaUrls, VideoRepository videos) {
        this.mediaUrls = mediaUrls;
        this.videos = videos;
    }

    @SchemaMapping(typeName = "Sound", field = "audioUrl")
    public String audioUrl(Sound sound) {
        return mediaUrls.url(sound.getAudioKey());
    }

    /**
     * Propriétaire du son.
     *
     * <p>Passe par le chargeur d'utilisateurs : {@code open-in-view} est désactivé, donc la
     * relation paresseuse ne peut pas être suivie ici, et la résoudre une par une ajouterait
     * une requête par son de la page (R6). Lire l'identifiant du mandataire n'ouvre pas de
     * session : Hibernate le connaît sans charger la ligne.
     */
    @SchemaMapping(typeName = "Sound", field = "owner")
    public CompletableFuture<User> owner(Sound sound, DataLoader<UUID, User> usersById) {
        User proprietaire = sound.getOwner();
        return proprietaire == null
                ? CompletableFuture.completedFuture(null)
                : usersById.load(proprietaire.getId());
    }

    /**
     * Vidéos publiques qui reprennent ce son.
     *
     * <p>Seulement les publiques : une vidéo privée ou réservée aux abonnés ne doit pas
     * devenir visible parce qu'elle partage une bande son.
     */
    @SchemaMapping(typeName = "Sound", field = "videos")
    @Transactional(readOnly = true)
    public VideoPage videos(Sound sound, @Argument Integer first, @Argument String after) {
        int taille = taille(first);
        PageRequest page = PageRequest.of(0, taille + 1);

        List<Video> trouvees;
        if (after == null) {
            trouvees = videos.bySoundFirst(sound.getId(), VideoStatus.PUBLISHED,
                    VideoVisibility.PUBLIC, page);
        } else {
            String[] parties = Cursors.decode(after, 2);
            trouvees = videos.bySoundAfter(sound.getId(), VideoStatus.PUBLISHED,
                    VideoVisibility.PUBLIC, Instant.parse(parties[0]),
                    UUID.fromString(parties[1]), page);
        }

        boolean encore = trouvees.size() > taille;
        List<Video> items = encore ? trouvees.subList(0, taille) : trouvees;
        if (items.isEmpty()) {
            return new VideoPage(List.of(), null, false);
        }
        Video derniere = items.get(items.size() - 1);
        String suivant = encore
                ? Cursors.encode(derniere.getPublishedAt(), derniere.getId())
                : null;
        return new VideoPage(List.copyOf(items), suivant, encore);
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
