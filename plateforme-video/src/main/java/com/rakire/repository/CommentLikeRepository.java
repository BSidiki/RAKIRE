package com.rakire.repository;

import com.rakire.domain.video.CommentLike;
import com.rakire.domain.video.CommentLikeId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface CommentLikeRepository extends JpaRepository<CommentLike, CommentLikeId> {

    /**
     * Crée le lien s'il n'existe pas ; renvoie 1 s'il a été créé.
     *
     * <p>Idempotent au niveau de la base : deux appuis rapprochés ne peuvent pas compter
     * deux fois, même en concurrence.
     */
    @Modifying
    @Query(value = """
           insert into comment_likes (comment_id, user_id, created_at)
           values (:commentId, :userId, :maintenant)
           on conflict do nothing
           """, nativeQuery = true)
    int insertIfAbsent(@Param("commentId") UUID commentId, @Param("userId") UUID userId,
                       @Param("maintenant") Instant maintenant);

    @Modifying
    @Query("delete from CommentLike l where l.id.commentId = :commentId and l.id.userId = :userId")
    int deleteLink(@Param("commentId") UUID commentId, @Param("userId") UUID userId);

    /** Parmi ces commentaires, ceux que l'utilisateur a aimés (R6 : une requête par page). */
    @Query("""
           select l.id.commentId from CommentLike l
           where l.id.userId = :userId and l.id.commentId in :commentIds
           """)
    List<UUID> findLikedAmong(@Param("userId") UUID userId,
                              @Param("commentIds") Collection<UUID> commentIds);
}
