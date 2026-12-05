package com.rakire.service;

import com.rakire.domain.enums.VideoQuality;
import com.rakire.domain.enums.VideoStatus;
import com.rakire.domain.enums.VideoVisibility;
import com.rakire.domain.user.User;
import com.rakire.domain.video.Video;
import com.rakire.domain.video.VideoRendition;
import com.rakire.repository.UserRepository;
import com.rakire.repository.VideoRenditionRepository;
import com.rakire.repository.VideoRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Les fils : « Pour toi », « Abonnements », par hashtag, et le lot hors-ligne. */
@Service
public class FeedService {

    private final VideoRepository videos;
    private final VideoRenditionRepository renditions;
    private final UserRepository users;
    private final FeedProperties properties;
    private final SeenVideos vues;

    public FeedService(VideoRepository videos, VideoRenditionRepository renditions,
                       UserRepository users, FeedProperties properties, SeenVideos vues) {
        this.videos = videos;
        this.renditions = renditions;
        this.users = users;
        this.properties = properties;
        this.vues = vues;
    }

    /** Une page de vidéos, avec le curseur de la suivante. */
    public record Page(List<Video> items, String nextCursor, boolean hasMore) {}

    /** Position dans le fil « Pour toi » : le score et l'identifiant de la dernière ligne. */
    public record ScoreCursor(Double score, UUID id) {}

    /** Une vidéo de la tête de liste, avec son score une fois le bonus local appliqué. */
    private record Classee(UUID id, double score) {}

    /**
     * Ordre du fil : score décroissant, puis identifiant décroissant pour départager.
     *
     * <p>Les identifiants sont comparés sur leur écriture hexadécimale, et non par
     * {@link UUID#compareTo}, qui les traite comme deux entiers signés. C'est l'ordre de
     * PostgreSQL, et les deux doivent coïncider : la base choisit la tête de liste, le
     * reclassement se fait ici.
     */
    private static final Comparator<Classee> ORDRE_DU_FIL =
            Comparator.comparingDouble(Classee::score).reversed()
                    .thenComparing(c -> c.id().toString(), Comparator.reverseOrder());

    /**
     * Fil « Pour toi ».
     *
     * <p><strong>Limite connue</strong> : les vidéos déjà vues ne sont pas exclues. Le faire
     * demanderait de lire l'historique du spectateur à chaque page, ce qui coûte cher pour
     * un gain qui n'apparaît qu'après plusieurs sessions. À revoir quand l'usage le montrera.
     *
     * <p><strong>Comment il est classé</strong> : la base remonte, par l'index, les
     * {@code app.feed.head-size} meilleures vidéos selon le score matérialisé, puis le
     * bonus « même ville » est appliqué ici et la liste reclassée. Le score en base ne
     * dépendant plus de l'heure de lecture, une position reste valable d'une page à
     * l'autre — c'est ce qui rend le curseur fiable.
     *
     * <p><strong>Limite assumée</strong> : le fil s'arrête au bout de cette tête de liste,
     * et une vidéo de la ville du spectateur classée au-delà ne remonte jamais, faute
     * d'avoir été lue. Élargir {@code head-size} repousse la frontière au prix de chaque
     * page ; la lever pour de bon demande un classement par ville (R24).
     *
     * <p>Les vidéos déjà vues sont écartées quand cette mémoire est tenue
     * ({@link SeenVideos}). Elles le sont <strong>après</strong> la lecture de la tête de
     * liste, pas avant : un spectateur qui a vu l'essentiel du haut du classement reçoit
     * donc une page plus courte, voire vide, plutôt que la suite du classement.
     *
     * <p>Limite résiduelle : le score change à chaque passage de {@link FeedScoreJob}. Une
     * vidéo peut donc être vue deux fois, ou sautée, si un recalcul tombe entre deux pages.
     * C'est le prix d'un fil classé plutôt que chronologique.
     */
    @Transactional(readOnly = true)
    public Page pourToi(UUID moi, ScoreCursor curseur, int taille) {
        Integer villeId = villeDe(moi);
        Set<UUID> dejaVues = vues.dejaVues(moi);

        List<Classee> tete = videos.forYouHead(
                        moi == null ? null : moi.toString(),
                        (double) properties.window().toSeconds(),
                        properties.headSize())
                .stream()
                .filter(ligne -> !dejaVues.contains((UUID) ligne[0]))
                .map(ligne -> new Classee((UUID) ligne[0], scoreLocal(ligne, villeId)))
                .sorted(ORDRE_DU_FIL)
                .toList();

        List<Classee> apresCurseur = tete.stream()
                .filter(c -> curseur == null || ORDRE_DU_FIL.compare(
                        c, new Classee(curseur.id(), curseur.score())) > 0)
                .toList();

        boolean encore = apresCurseur.size() > taille;
        List<Classee> retenues = encore ? apresCurseur.subList(0, taille) : apresCurseur;
        if (retenues.isEmpty()) {
            return new Page(List.of(), null, false);
        }

        List<Video> ordonnees = dansLOrdre(retenues.stream().map(Classee::id).toList());

        Classee derniere = retenues.get(retenues.size() - 1);
        String suivant = encore
                ? com.rakire.graphql.Cursors.encode(derniere.score(), derniere.id())
                : null;
        return new Page(ordonnees, suivant, encore);
    }

    /**
     * Score du classement une fois le bonus « même ville » appliqué.
     *
     * <p>Ce bonus ne peut pas être matérialisé : il dépend du spectateur, pas de la vidéo.
     * Il s'applique donc ici, sur la tête de liste déjà remontée par l'index.
     */
    private double scoreLocal(Object[] ligne, Integer villeDuSpectateur) {
        double score = ((Number) ligne[1]).doubleValue();
        Integer villeDeLaVideo = (Integer) ligne[2];
        boolean memeVille = villeDuSpectateur != null && villeDuSpectateur.equals(villeDeLaVideo);
        return memeVille ? score * properties.cityBonus() : score;
    }

    @Transactional(readOnly = true)
    public Page abonnements(UUID moi, Instant apresDate, UUID apresId, int taille) {
        PageRequest page = PageRequest.of(0, taille + 1);
        List<Video> trouvees = apresDate == null
                ? videos.abonnementsFirst(moi, VideoStatus.PUBLISHED, VideoVisibility.PRIVATE, page)
                : videos.abonnementsAfter(moi, VideoStatus.PUBLISHED, VideoVisibility.PRIVATE,
                        apresDate, apresId, page);
        return parDate(trouvees, taille);
    }

    @Transactional(readOnly = true)
    public Page parHashtag(String tag, Instant apresDate, UUID apresId, int taille) {
        PageRequest page = PageRequest.of(0, taille + 1);
        List<Video> trouvees = apresDate == null
                ? videos.byHashtagFirst(tag, VideoStatus.PUBLISHED, VideoVisibility.PUBLIC, page)
                : videos.byHashtagAfter(tag, VideoStatus.PUBLISHED, VideoVisibility.PUBLIC,
                        apresDate, apresId, page);
        return parDate(trouvees, taille);
    }

    /**
     * Lot à précharger en Wi-Fi pour la lecture hors-ligne.
     *
     * <p>C'est la fonction « économie de data » : on remplit un budget d'octets avec les
     * vidéos les mieux classées, en comptant la <strong>qualité la plus légère</strong>,
     * seule pertinente pour du préchargement. Une vidéo dont la taille est inconnue est
     * écartée plutôt que comptée pour zéro — sans quoi le budget serait dépassé sans
     * prévenir, sur une connexion facturée au mégaoctet.
     */
    @Transactional(readOnly = true)
    public List<Video> lotHorsLigne(UUID moi, long budgetOctets) {
        if (budgetOctets <= 0) {
            return List.of();
        }
        // On regarde large : beaucoup de candidates seront écartées faute de taille connue.
        Page candidates = pourToi(moi, null, 50);
        if (candidates.items().isEmpty()) {
            return List.of();
        }

        Map<UUID, Long> tailles = taillesLesPlusLegeres(
                candidates.items().stream().map(Video::getId).toList());

        List<Video> lot = new ArrayList<>();
        long cumul = 0;
        for (Video video : candidates.items()) {
            Long taille = tailles.get(video.getId());
            if (taille == null || taille <= 0) {
                continue;
            }
            if (cumul + taille > budgetOctets) {
                continue;   // on continue : une vidéo plus légère peut encore tenir
            }
            lot.add(video);
            cumul += taille;
        }
        return lot;
    }

    /** Taille de la qualité la plus basse disponible, par vidéo. */
    private Map<UUID, Long> taillesLesPlusLegeres(List<UUID> videoIds) {
        Map<UUID, Long> parVideo = new LinkedHashMap<>();
        Map<UUID, VideoQuality> meilleure = new LinkedHashMap<>();

        for (VideoRendition rendition : renditions.findByVideoIds(videoIds)) {
            UUID videoId = rendition.getId().getVideoId();
            VideoQuality qualite = rendition.getId().getQuality();
            VideoQuality actuelle = meilleure.get(videoId);
            if (actuelle == null || qualite.compareTo(actuelle) < 0) {
                meilleure.put(videoId, qualite);
                parVideo.put(videoId, rendition.getSizeBytes());
            }
        }
        return parVideo;
    }

    private Page parDate(List<Video> trouvees, int taille) {
        boolean encore = trouvees.size() > taille;
        List<Video> items = encore ? trouvees.subList(0, taille) : trouvees;
        if (items.isEmpty()) {
            return new Page(List.of(), null, false);
        }
        Video derniere = items.get(items.size() - 1);
        String suivant = encore
                ? com.rakire.graphql.Cursors.encode(derniere.getPublishedAt(), derniere.getId())
                : null;
        return new Page(List.copyOf(items), suivant, encore);
    }

    /**
     * Recharge les vidéos en conservant l'ordre du classement : {@code findAllById} ne le
     * garantit pas.
     */
    private List<Video> dansLOrdre(List<UUID> ids) {
        Map<UUID, Video> parId = new LinkedHashMap<>();
        videos.avecAuteur(ids).forEach(v -> parId.put(v.getId(), v));
        return ids.stream().map(parId::get).filter(java.util.Objects::nonNull).toList();
    }

    private Integer villeDe(UUID moi) {
        if (moi == null) {
            return null;
        }
        return users.findById(moi)
                .map(User::getCity)
                .map(ville -> ville.getId())
                .orElse(null);
    }

    /** Ordre des qualités, de la plus légère à la plus lourde. */
    static final Comparator<VideoQuality> DE_LA_PLUS_LEGERE = Comparator.naturalOrder();
}
