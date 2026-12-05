package com.rakire.repository;

import com.rakire.domain.video.VideoLike;
import com.rakire.domain.video.VideoLikeId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface VideoLikeRepository extends JpaRepository<VideoLike, VideoLikeId> {

    /**
     * Parmi ces vidéos, celles que l'utilisateur a aimées.
     *
     * <p>Une requête pour toute une page : {@code likedByMe} est le champ que le CLAUDE.md
     * désigne nommément comme devant passer par un DataLoader (R6).
     */
    @Query("""
           select l.id.videoId from VideoLike l
           where l.id.userId = :userId and l.id.videoId in :videoIds
           """)
    List<UUID> findLikedAmong(@Param("userId") UUID userId, @Param("videoIds") Collection<UUID> videoIds);

    /**
     * Crée le lien s'il n'existe pas ; renvoie 1 s'il a été créé.
     *
     * <p>La clé primaire (user_id, video_id) et {@code ON CONFLICT DO NOTHING} rendent
     * l'opération idempotente : un double appui — banal sur une connexion lente, où le
     * retour tarde — ne peut pas compter deux fois.
     */
    @Modifying
    @Query(value = """
           insert into likes (user_id, video_id, created_at)
           values (:userId, :videoId, :maintenant)
           on conflict do nothing
           """, nativeQuery = true)
    int insertIfAbsent(@Param("userId") UUID userId, @Param("videoId") UUID videoId,
                       @Param("maintenant") Instant maintenant);

    @Modifying
    @Query("delete from VideoLike l where l.id.userId = :userId and l.id.videoId = :videoId")
    int deleteLink(@Param("userId") UUID userId, @Param("videoId") UUID videoId);
}
