package com.rakire.repository;

import com.rakire.domain.user.Follow;
import com.rakire.domain.user.FollowId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface FollowRepository extends JpaRepository<Follow, FollowId> {

    /**
     * Parmi {@code cibles}, celles que {@code moi} suit.
     *
     * <p>Une seule requête pour toute une page : c'est ce qui remplace un appel par
     * utilisateur affiché (voir R6 dans docs/RISQUES.md).
     */
    @Query("""
           select f.id.followeeId from Follow f
           where f.id.followerId = :moi and f.id.followeeId in :cibles
           """)
    List<UUID> findFolloweesAmong(@Param("moi") UUID moi, @Param("cibles") Collection<UUID> cibles);

    /** Parmi {@code cibles}, celles qui suivent {@code moi}. */
    @Query("""
           select f.id.followerId from Follow f
           where f.id.followeeId = :moi and f.id.followerId in :cibles
           """)
    List<UUID> findFollowersAmong(@Param("moi") UUID moi, @Param("cibles") Collection<UUID> cibles);

    /**
     * Crée le lien s'il n'existe pas déjà, et indique s'il a réellement été créé.
     *
     * <p>{@code ON CONFLICT DO NOTHING} rend l'opération idempotente au niveau de la base :
     * deux appuis rapprochés, ou deux requêtes concurrentes, ne peuvent pas créer deux
     * liens ni compter deux fois l'abonné. Le nombre de lignes renvoyé dit s'il faut
     * incrémenter les compteurs.
     */
    @Modifying
    @Query(value = """
           insert into follows (follower_id, followee_id, created_at)
           values (:follower, :followee, :maintenant)
           on conflict do nothing
           """, nativeQuery = true)
    int insertIfAbsent(@Param("follower") UUID follower, @Param("followee") UUID followee,
                       @Param("maintenant") Instant maintenant);

    @Modifying
    @Query("delete from Follow f where f.id.followerId = :follower and f.id.followeeId = :followee")
    int deleteLink(@Param("follower") UUID follower, @Param("followee") UUID followee);

    /** Supprime les liens dans les deux sens ; renvoie ceux qui existaient. */
    @Query("""
           select f from Follow f
           where (f.id.followerId = :a and f.id.followeeId = :b)
              or (f.id.followerId = :b and f.id.followeeId = :a)
           """)
    List<Follow> findBothDirections(@Param("a") UUID a, @Param("b") UUID b);

    boolean existsByIdFollowerIdAndIdFolloweeId(UUID followerId, UUID followeeId);
}
