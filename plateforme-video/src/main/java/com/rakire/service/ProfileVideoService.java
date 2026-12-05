package com.rakire.service;

import com.rakire.domain.enums.VideoStatus;
import com.rakire.domain.enums.VideoVisibility;
import com.rakire.domain.video.Video;
import com.rakire.graphql.Cursors;
import com.rakire.repository.FollowRepository;
import com.rakire.repository.UserBlockRepository;
import com.rakire.repository.VideoRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Les vidéos affichées sur le profil de quelqu'un.
 *
 * <p>Tout l'enjeu tient dans une question : <strong>qui regarde ?</strong> La même page
 * ne montre pas la même chose au propriétaire, à un abonné et à un inconnu. Se tromper ici
 * ne produit pas un bug visible mais une fuite : des vidéos privées offertes à tout le
 * monde. C'est pourquoi la décision est prise en un seul endroit, avant la requête, et non
 * dispersée dans des filtres.
 */
@Service
public class ProfileVideoService {

    private final VideoRepository videos;
    private final FollowRepository follows;
    private final UserBlockRepository blocks;

    public ProfileVideoService(VideoRepository videos, FollowRepository follows,
                               UserBlockRepository blocks) {
        this.videos = videos;
        this.follows = follows;
        this.blocks = blocks;
    }

    /** Une page de vidéos, et de quoi demander la suivante. */
    public record Page(List<Video> items, String nextCursor, boolean hasMore) {
        static Page vide() {
            return new Page(List.of(), null, false);
        }
    }

    /**
     * Les vidéos du profil {@code auteurId}, vues par {@code moi} (éventuellement null).
     *
     * @param apresDate position dans la pagination, null pour la première page
     */
    @Transactional(readOnly = true)
    public Page duProfil(UUID auteurId, UUID moi, Instant apresDate, UUID apresId, int taille) {
        boolean cEstMoi = moi != null && moi.equals(auteurId);

        // Un blocage, dans un sens ou dans l'autre, ferme le profil. Le propriétaire est
        // évidemment épargné : on ne se bloque pas soi-même, mais la vérification coûterait
        // une requête inutile.
        if (!cEstMoi && moi != null
                && !blocks.findBlockedEitherWayAmong(moi, List.of(auteurId)).isEmpty()) {
            return Page.vide();
        }

        Set<VideoVisibility> visibilites = visibilitesVisiblesPar(auteurId, moi, cEstMoi);
        Set<VideoStatus> statuts = statutsVisiblesPar(cEstMoi);

        // Une de plus que demandé : c'est ainsi qu'on sait s'il reste une page, sans
        // compter la table entière.
        PageRequest page = PageRequest.of(0, taille + 1);
        List<Video> trouvees = apresDate == null
                ? videos.profilFirst(auteurId, visibilites, statuts, VideoStatus.REJECTED, page)
                : videos.profilAfter(auteurId, visibilites, statuts, VideoStatus.REJECTED,
                        apresDate, apresId, page);

        return decouper(trouvees, taille);
    }

    /**
     * Ce que le visiteur a le droit de voir.
     *
     * <p>Le propriétaire voit tout, y compris ses vidéos privées. Un abonné voit en plus du
     * public ce qui est réservé aux abonnés. Tout le reste ne voit que le public — une
     * requête anonyme comprise.
     */
    private Set<VideoVisibility> visibilitesVisiblesPar(UUID auteurId, UUID moi, boolean cEstMoi) {
        if (cEstMoi) {
            return Set.of(VideoVisibility.PUBLIC, VideoVisibility.FOLLOWERS,
                    VideoVisibility.PRIVATE);
        }
        if (moi != null && follows.existsByIdFollowerIdAndIdFolloweeId(moi, auteurId)) {
            return Set.of(VideoVisibility.PUBLIC, VideoVisibility.FOLLOWERS);
        }
        return Set.of(VideoVisibility.PUBLIC);
    }

    /**
     * Le propriétaire voit aussi ses vidéos en cours de traitement, et celles que le
     * traitement a refusées.
     *
     * <p>En cours : il constate que sa publication a été prise en compte, pendant les
     * minutes du transcodage. Refusées : sans cela, une vidéo trop longue disparaissait
     * sans un mot, et son auteur ne pouvait pas savoir qu'il fallait la raccourcir.
     *
     * <p>Seuls les refus <strong>techniques</strong> sont montrés — ceux qui portent un
     * motif (V9). La modération masque aussi avec le statut {@code REJECTED}, mais sans
     * motif : ces vidéos-là, comme les retirées, ne réapparaissent pour personne, et une
     * décision de modération ne se contourne pas en regardant son propre profil. Le filtre
     * est dans la requête ({@link VideoRepository#profilFirst}).
     */
    private Set<VideoStatus> statutsVisiblesPar(boolean cEstMoi) {
        return cEstMoi
                ? Set.of(VideoStatus.PUBLISHED, VideoStatus.PROCESSING, VideoStatus.REJECTED)
                : Set.of(VideoStatus.PUBLISHED);
    }

    private Page decouper(List<Video> trouvees, int taille) {
        if (trouvees.isEmpty()) {
            return Page.vide();
        }
        boolean encore = trouvees.size() > taille;
        List<Video> items = encore ? trouvees.subList(0, taille) : trouvees;
        Video derniere = items.get(items.size() - 1);
        String curseur = encore
                ? Cursors.encode(derniere.getCreatedAt(), derniere.getId())
                : null;
        return new Page(List.copyOf(items), curseur, encore);
    }
}
