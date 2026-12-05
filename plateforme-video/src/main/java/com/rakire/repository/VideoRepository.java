package com.rakire.repository;

import com.rakire.domain.enums.TargetType;
import com.rakire.domain.enums.VideoStatus;
import com.rakire.domain.enums.VideoVisibility;
import com.rakire.domain.video.Video;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface VideoRepository extends JpaRepository<Video, UUID> {

    @EntityGraph(attributePaths = "author")
    Slice<Video> findByAuthorIdAndStatusOrderByCreatedAtDesc(UUID authorId, VideoStatus status, Pageable page);

    /**
     * Fil « Abonnements », paginé par date de publication.
     *
     * <p>Les enums passent par des paramètres et non par des littéraux JPQL : écrits en dur,
     * Hibernate les rend en {@code 'PUBLISHED'::VideoStatus}, or le type PostgreSQL s'appelle
     * {@code video_status} — la requête échouait à l'exécution.
     */
    @Query("""
           select v from Video v
           where v.status = :statut
             and v.visibility <> :visibiliteExclue
             and v.publishedAt < :before
             and v.author.id in (select f.id.followeeId from Follow f where f.id.followerId = :userId)
           order by v.publishedAt desc
           """)
    @EntityGraph(attributePaths = "author")
    Slice<Video> followingFeed(@Param("userId") UUID userId,
                               @Param("before") Instant before,
                               @Param("statut") VideoStatus statut,
                               @Param("visibiliteExclue") VideoVisibility visibiliteExclue,
                               Pageable page);

    default Slice<Video> followingFeed(UUID userId, Instant before, Pageable page) {
        return followingFeed(userId, before, VideoStatus.PUBLISHED, VideoVisibility.PRIVATE, page);
    }

    @Query("""
           select v from Video v
           where v.sound.id = :soundId and v.status = :statut
           order by v.viewCount desc
           """)
    @EntityGraph(attributePaths = "author")
    Slice<Video> findBySound(@Param("soundId") UUID soundId,
                             @Param("statut") VideoStatus statut,
                             Pageable page);

    /**
     * Compteurs dénormalisés : incrément calculé par la base, jamais lu puis réécrit.
     *
     * <p>{@code clearAutomatically} pour que la mutation renvoie le compteur à jour et non
     * celui d'avant — même piège que sur les abonnés.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Video v set v.likeCount = v.likeCount + :delta where v.id = :id")
    int addLikeCount(@Param("id") UUID id, @Param("delta") int delta);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Video v set v.commentCount = v.commentCount + :delta where v.id = :id")
    int addCommentCount(@Param("id") UUID id, @Param("delta") int delta);

    /**
     * Compteur de vues : incrément direct, sans vider la session.
     *
     * <p>Contrairement aux autres, il n'est jamais relu dans la foulée — {@code recordViews}
     * renvoie un booléen. Vider la session à chaque vidéo d'un lot coûterait cher pour rien.
     */
    @Modifying
    @Query("update Video v set v.viewCount = v.viewCount + :delta where v.id = :id")
    int addViewCount(@Param("id") UUID id, @Param("delta") long delta);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Video v set v.shareCount = v.shareCount + 1 where v.id = :id")
    int incrementShareCount(@Param("id") UUID id);

    /**
     * Fil « Pour toi » : la tête du classement, avec le score et la ville de chaque vidéo.
     *
     * <p>Requête native : elle lit {@code feed_score}, une colonne que l'entité expose mais
     * qu'aucun code métier ne doit manipuler, et ne renvoie que ce qui sert au classement —
     * les entités sont rechargées ensuite.
     *
     * <p><strong>Le tri est porté par un index</strong> ({@code idx_videos_feed_score}).
     * C'est tout l'intérêt d'avoir matérialisé le score : PostgreSQL parcourt l'index dans
     * l'ordre voulu et s'arrête à {@code taille}, au lieu de lire et trier toutes les
     * vidéos du mois à chaque page (R24).
     *
     * <p><strong>Le bonus « même ville » n'est pas ici.</strong> Il dépend du spectateur,
     * donc aucun index ne peut le porter : la ville est renvoyée et le bonus appliqué en
     * mémoire par {@link com.rakire.service.FeedService}, sur cette tête de liste.
     *
     * <p>Sont écartées les vidéos du spectateur lui-même et celles des comptes bloqués,
     * dans un sens comme dans l'autre : un blocage doit couper la visibilité des deux côtés.
     *
     * @param moi     spectateur, ou {@code null} pour un visiteur anonyme
     * @param fenetre ancienneté maximale, en secondes
     * @param taille  nombre de lignes lues avant reclassement
     * @return des lignes {@code (id, feed_score, city_id)}
     */
    @Query(value = """
           select v.id, v.feed_score, v.city_id
           from videos v
           where v.status = 'PUBLISHED'
             and v.visibility = 'PUBLIC'
             and v.published_at > now() - make_interval(secs => :fenetre)
             and (cast(:moi as uuid) is null or v.author_id <> cast(:moi as uuid))
             and (cast(:moi as uuid) is null or not exists (
                   select 1 from user_blocks b
                   where (b.blocker_id = cast(:moi as uuid) and b.blocked_id = v.author_id)
                      or (b.blocked_id = cast(:moi as uuid) and b.blocker_id = v.author_id)))
           order by v.feed_score desc, v.id desc
           limit :taille
           """, nativeQuery = true)
    List<Object[]> forYouHead(@Param("moi") String moi,
                              @Param("fenetre") double fenetre,
                              @Param("taille") int taille);

    /**
     * Vidéos portant ce hashtag, de la plus récente à la plus ancienne.
     *
     * <p><strong>Deux requêtes plutôt qu'un {@code :apresDate is null}.</strong> Sans
     * curseur, PostgreSQL refuse un paramètre dont il ne peut pas déduire le type — « could
     * not determine data type of parameter » — et il n'a rien pour typer un {@code ? is
     * null} isolé. La requête échouait donc à chaque premier appel, c'est-à-dire toujours.
     * Séparer les deux cas supprime au passage un {@code OR} que l'optimiseur ne pouvait
     * pas porter par l'index.
     */
    @Query("""
           select v from VideoHashtag vh
             join Video v on v.id = vh.id.videoId
             join Hashtag h on h.id = vh.id.hashtagId
           where h.tag = :tag
             and v.status = :statut
             and v.visibility = :visibilite
           order by v.publishedAt desc, v.id desc
           """)
    @EntityGraph(attributePaths = "author")
    List<Video> byHashtagFirst(@Param("tag") String tag,
                               @Param("statut") VideoStatus statut,
                               @Param("visibilite") VideoVisibility visibilite,
                               Pageable page);

    /** Page suivante du fil par hashtag. Voir {@link #byHashtagFirst}. */
    @Query("""
           select v from VideoHashtag vh
             join Video v on v.id = vh.id.videoId
             join Hashtag h on h.id = vh.id.hashtagId
           where h.tag = :tag
             and v.status = :statut
             and v.visibility = :visibilite
             and (v.publishedAt < :apresDate
                  or (v.publishedAt = :apresDate and v.id < :apresId))
           order by v.publishedAt desc, v.id desc
           """)
    @EntityGraph(attributePaths = "author")
    List<Video> byHashtagAfter(@Param("tag") String tag,
                               @Param("statut") VideoStatus statut,
                               @Param("visibilite") VideoVisibility visibilite,
                               @Param("apresDate") Instant apresDate,
                               @Param("apresId") UUID apresId,
                               Pageable page);

    /**
     * Fil « Abonnements » : les vidéos des comptes suivis.
     *
     * <p>Les vidéos réservées aux abonnés y ont leur place — c'est précisément le fil des
     * personnes qui les suivent. Les comptes bloqués en sont exclus dans les deux sens.
     */
    @Query("""
           select v from Video v
           where v.status = :statut
             and v.visibility <> :visibiliteExclue
             and v.author.id in (select f.id.followeeId from Follow f where f.id.followerId = :moi)
             and not exists (select 1 from UserBlock b
                             where (b.id.blockerId = :moi and b.id.blockedId = v.author.id)
                                or (b.id.blockedId = :moi and b.id.blockerId = v.author.id))
           order by v.publishedAt desc, v.id desc
           """)
    @EntityGraph(attributePaths = "author")
    List<Video> abonnementsFirst(@Param("moi") UUID moi,
                                 @Param("statut") VideoStatus statut,
                                 @Param("visibiliteExclue") VideoVisibility visibiliteExclue,
                                 Pageable page);

    /** Page suivante du fil des abonnements. Voir {@link #byHashtagFirst} pour le pourquoi. */
    @Query("""
           select v from Video v
           where v.status = :statut
             and v.visibility <> :visibiliteExclue
             and v.author.id in (select f.id.followeeId from Follow f where f.id.followerId = :moi)
             and not exists (select 1 from UserBlock b
                             where (b.id.blockerId = :moi and b.id.blockedId = v.author.id)
                                or (b.id.blockedId = :moi and b.id.blockerId = v.author.id))
             and (v.publishedAt < :apresDate
                  or (v.publishedAt = :apresDate and v.id < :apresId))
           order by v.publishedAt desc, v.id desc
           """)
    @EntityGraph(attributePaths = "author")
    List<Video> abonnementsAfter(@Param("moi") UUID moi,
                                 @Param("statut") VideoStatus statut,
                                 @Param("visibiliteExclue") VideoVisibility visibiliteExclue,
                                 @Param("apresDate") Instant apresDate,
                                 @Param("apresId") UUID apresId,
                                 Pageable page);

    /**
     * Vidéos publiques qui reprennent ce son, de la plus récente à la plus ancienne.
     *
     * <p>Première page et page suivante séparées, comme les autres fils paginés (R29).
     */
    @Query("""
           select v from Video v
           where v.sound.id = :soundId
             and v.status = :statut
             and v.visibility = :visibilite
           order by v.publishedAt desc, v.id desc
           """)
    @EntityGraph(attributePaths = "author")
    List<Video> bySoundFirst(@Param("soundId") UUID soundId,
                             @Param("statut") VideoStatus statut,
                             @Param("visibilite") VideoVisibility visibilite,
                             Pageable page);

    /** Page suivante des vidéos d'un son. Voir {@link #bySoundFirst}. */
    @Query("""
           select v from Video v
           where v.sound.id = :soundId
             and v.status = :statut
             and v.visibility = :visibilite
             and (v.publishedAt < :apresDate
                  or (v.publishedAt = :apresDate and v.id < :apresId))
           order by v.publishedAt desc, v.id desc
           """)
    @EntityGraph(attributePaths = "author")
    List<Video> bySoundAfter(@Param("soundId") UUID soundId,
                             @Param("statut") VideoStatus statut,
                             @Param("visibilite") VideoVisibility visibilite,
                             @Param("apresDate") Instant apresDate,
                             @Param("apresId") UUID apresId,
                             Pageable page);

    /** Vidéos publiques faisant la promotion d'un événement, de la plus récente à la plus ancienne. */
    @Query("""
           select v from Video v
           where v.event.id = :eventId
             and v.status = :statut
             and v.visibility = :visibilite
           order by v.publishedAt desc, v.id desc
           """)
    @EntityGraph(attributePaths = "author")
    List<Video> byEventFirst(@Param("eventId") UUID eventId,
                             @Param("statut") VideoStatus statut,
                             @Param("visibilite") VideoVisibility visibilite,
                             Pageable page);

    /** Page suivante. Voir {@link #byEventFirst}. */
    @Query("""
           select v from Video v
           where v.event.id = :eventId
             and v.status = :statut
             and v.visibility = :visibilite
             and (v.publishedAt < :apresDate
                  or (v.publishedAt = :apresDate and v.id < :apresId))
           order by v.publishedAt desc, v.id desc
           """)
    @EntityGraph(attributePaths = "author")
    List<Video> byEventAfter(@Param("eventId") UUID eventId,
                             @Param("statut") VideoStatus statut,
                             @Param("visibilite") VideoVisibility visibilite,
                             @Param("apresDate") Instant apresDate,
                             @Param("apresId") UUID apresId,
                             Pageable page);

    /** Vidéos restées en cours de traitement : reprises par le worker après un redémarrage. */
    @Query("select v from Video v where v.status = :statut order by v.createdAt asc")
    List<Video> findByStatus(@Param("statut") VideoStatus statut, Pageable page);

    /**
     * Vidéos affichées sur un profil, première page.
     *
     * <p>Trié sur {@code createdAt} et non sur {@code publishedAt}, contrairement aux fils :
     * le propriétaire voit aussi ses vidéos en cours de traitement, dont la date de
     * publication est nulle. Trier dessus ferait sortir ces vidéos de la pagination.
     *
     * <p>Les visibilités et les statuts autorisés sont décidés par l'appelant, qui seul sait
     * qui regarde : le propriétaire voit tout, un abonné voit en plus les vidéos réservées
     * aux abonnés, un visiteur ne voit que le public.
     *
     * <p>Le {@code join fetch} sur l'auteur n'est pas une optimisation : {@code open-in-view}
     * est désactivé, et GraphQL lit {@code author.username} bien après la fermeture de la
     * transaction. Sans lui, chaque vidéo échoue sur une {@code LazyInitializationException}.
     */
    @Query("""
           select v from Video v
           where v.author.id = :auteurId
             and v.visibility in :visibilites
             and v.status in :statuts
             and (v.status <> :refusee or v.rejectionReason is not null)
           order by v.createdAt desc, v.id desc
           """)
    @EntityGraph(attributePaths = "author")
    List<Video> profilFirst(@Param("auteurId") UUID auteurId,
                            @Param("visibilites") Collection<VideoVisibility> visibilites,
                            @Param("statuts") Collection<VideoStatus> statuts,
                            @Param("refusee") VideoStatus refusee,
                            Pageable page);

    /**
     * Page suivante d'un profil. Voir {@link #profilFirst}.
     *
     * <p>Requête séparée plutôt qu'un {@code :apresDate is null or ...} : sur PostgreSQL,
     * comparer un paramètre {@code Instant} à null dans la clause échoue, et l'optimiseur ne
     * porterait pas le {@code OR} par l'index (R29).
     */
    @Query("""
           select v from Video v
           where v.author.id = :auteurId
             and v.visibility in :visibilites
             and v.status in :statuts
             and (v.status <> :refusee or v.rejectionReason is not null)
             and (v.createdAt < :apresDate
                  or (v.createdAt = :apresDate and v.id < :apresId))
           order by v.createdAt desc, v.id desc
           """)
    @EntityGraph(attributePaths = "author")
    List<Video> profilAfter(@Param("auteurId") UUID auteurId,
                            @Param("visibilites") Collection<VideoVisibility> visibilites,
                            @Param("statuts") Collection<VideoStatus> statuts,
                            @Param("refusee") VideoStatus refusee,
                            @Param("apresDate") Instant apresDate,
                            @Param("apresId") UUID apresId,
                            Pageable page);

    /**
     * Vidéos par identifiants, <strong>auteur compris</strong>.
     *
     * <p>Remplace {@code findAllById} partout où le résultat part vers GraphQL :
     * {@code open-in-view} est désactivé, et lire {@code author.username} après la
     * fermeture de la transaction échoue sur une {@code LazyInitializationException}.
     * L'ordre n'est pas garanti, l'appelant le rétablit.
     */
    @Query("select v from Video v where v.id in :ids")
    @EntityGraph(attributePaths = "author")
    List<Video> avecAuteur(@Param("ids") Collection<UUID> ids);

    /**
     * Vidéos publiques récentes dont la légende n'a pas été analysée (R42). Seules les
     * vidéos publiques : on ne transmet pas au fournisseur ce que l'auteur n'a pas rendu
     * public. Une légende vide n'a rien à analyser.
     */
    @Query("""
           select v from Video v
           where v.status = :publiee
             and v.visibility = :publique
             and v.publishedAt > :depuis
             and v.caption is not null and v.caption <> ''
             and not exists (select 1 from ModerationResult m
                             where m.targetType = :type and m.targetId = v.id
                               and m.provider = :fournisseur)
           order by v.publishedAt asc
           """)
    List<Video> legendesNonAnalysees(@Param("publiee") VideoStatus publiee,
                                     @Param("publique") VideoVisibility publique,
                                     @Param("depuis") Instant depuis,
                                     @Param("type") TargetType type,
                                     @Param("fournisseur") String fournisseur,
                                     Pageable page);

    /**
     * Vidéos publiques récentes dont la transcription, arrivée après la publication, n'a
     * pas encore été analysée — second passage, distinct de celui de la légende.
     */
    @Query("""
           select v from Video v
           where v.status = :publiee
             and v.visibility = :publique
             and v.publishedAt > :depuis
             and v.transcript is not null
             and not exists (select 1 from ModerationResult m
                             where m.targetType = :type and m.targetId = v.id
                               and m.provider = :fournisseur)
           order by v.publishedAt asc
           """)
    List<Video> transcriptionsNonAnalysees(@Param("publiee") VideoStatus publiee,
                                           @Param("publique") VideoVisibility publique,
                                           @Param("depuis") Instant depuis,
                                           @Param("type") TargetType type,
                                           @Param("fournisseur") String fournisseur,
                                           Pageable page);
}
