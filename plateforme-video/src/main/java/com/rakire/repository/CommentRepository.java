package com.rakire.repository;

import com.rakire.domain.enums.TargetType;
import com.rakire.domain.enums.ContentStatus;
import com.rakire.domain.video.Comment;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CommentRepository extends JpaRepository<Comment, UUID> {

    /** Un commentaire encore visible, auteur compris. */
    @EntityGraph(attributePaths = "user")
    Optional<Comment> findByIdAndStatus(UUID id, ContentStatus status);

    /**
     * Commentaires de premier niveau, du plus récent au plus ancien.
     *
     * <p>Pagination par clé sur (createdAt, id) : un OFFSET ferait sauter ou réapparaître
     * des lignes dès qu'un commentaire est ajouté pendant la consultation.
     */
    @EntityGraph(attributePaths = "user")
    @Query("""
           select c from Comment c
           where c.video.id = :videoId and c.parent is null and c.status = :statut
           order by c.createdAt desc, c.id desc
           """)
    List<Comment> findTopLevelFirst(@Param("videoId") UUID videoId,
                                    @Param("statut") ContentStatus statut,
                                    Pageable page);

    /**
     * Page suivante des commentaires de premier niveau. Voir {@link #findTopLevelFirst}.
     *
     * <p>Deux requêtes plutôt qu'un {@code :apresDate is null or ...} : sur PostgreSQL,
     * comparer à null un paramètre {@code Instant} fait échouer la requête (R29). La première
     * page des commentaires n'avait jamais fonctionné, même sur une vidéo sans commentaire.
     *
     * <p>L'auteur est chargé avec le commentaire : {@code open-in-view} est désactivé, et
     * GraphQL lit {@code author.username} après la fermeture de la transaction.
     */
    @EntityGraph(attributePaths = "user")
    @Query("""
           select c from Comment c
           where c.video.id = :videoId and c.parent is null and c.status = :statut
             and (c.createdAt < :apresDate
                  or (c.createdAt = :apresDate and c.id < :apresId))
           order by c.createdAt desc, c.id desc
           """)
    List<Comment> findTopLevelAfter(@Param("videoId") UUID videoId,
                                    @Param("statut") ContentStatus statut,
                                    @Param("apresDate") Instant apresDate,
                                    @Param("apresId") UUID apresId,
                                    Pageable page);

    /** Réponses, du plus ancien au plus récent : on lit un fil de discussion dans l'ordre. */
    @EntityGraph(attributePaths = "user")
    @Query("""
           select c from Comment c
           where c.parent.id = :parentId and c.status = :statut
           order by c.createdAt asc, c.id asc
           """)
    List<Comment> findRepliesFirst(@Param("parentId") UUID parentId,
                                   @Param("statut") ContentStatus statut,
                                   Pageable page);

    /** Page suivante des réponses. Voir {@link #findTopLevelAfter} pour la séparation. */
    @EntityGraph(attributePaths = "user")
    @Query("""
           select c from Comment c
           where c.parent.id = :parentId and c.status = :statut
             and (c.createdAt > :apresDate
                  or (c.createdAt = :apresDate and c.id > :apresId))
           order by c.createdAt asc, c.id asc
           """)
    List<Comment> findRepliesAfter(@Param("parentId") UUID parentId,
                                   @Param("statut") ContentStatus statut,
                                   @Param("apresDate") Instant apresDate,
                                   @Param("apresId") UUID apresId,
                                   Pageable page);

    /** Réponses de plusieurs commentaires en une requête (R6). */
    @Query("""
           select c from Comment c
           where c.parent.id in :parentIds and c.status = :statut
           order by c.createdAt asc
           """)
    @EntityGraph(attributePaths = "user")
    List<Comment> findRepliesFor(@Param("parentIds") Collection<UUID> parentIds,
                                 @Param("statut") ContentStatus statut);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Comment c set c.likeCount = c.likeCount + :delta where c.id = :id")
    int addLikeCount(@Param("id") UUID id, @Param("delta") int delta);

    /** Nombre de réponses visibles, pour décrémenter le compteur de la vidéo. */
    @Query("select count(c) from Comment c where c.parent.id = :parentId and c.status = :statut")
    long countReplies(@Param("parentId") UUID parentId, @Param("statut") ContentStatus statut);

    /**
     * Commentaires visibles, récents, qu'aucune analyse n'a encore vus : ce que le pré-tri
     * à la publication doit examiner (R42). Le plus ancien d'abord, pour qu'aucun ne reste
     * en arrière si le flux dépasse ce qu'un passage peut traiter.
     */
    @Query("""
           select c from Comment c
           where c.status = :visible
             and c.createdAt > :depuis
             and not exists (select 1 from ModerationResult m
                             where m.targetType = :type and m.targetId = c.id)
           order by c.createdAt asc
           """)
    List<Comment> nonAnalysesDepuis(@Param("visible") ContentStatus visible,
                                    @Param("depuis") Instant depuis,
                                    @Param("type") TargetType type,
                                    Pageable page);
}
