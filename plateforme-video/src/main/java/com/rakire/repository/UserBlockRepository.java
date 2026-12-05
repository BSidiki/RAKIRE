package com.rakire.repository;

import com.rakire.domain.user.UserBlock;
import com.rakire.domain.user.UserBlockId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface UserBlockRepository extends JpaRepository<UserBlock, UserBlockId> {

    /**
     * Parmi {@code autres}, celles qui sont en situation de blocage avec {@code moi},
     * dans un sens ou dans l'autre.
     *
     * <p>Une seule requête pour toute une page. Le blocage est volontairement symétrique
     * du point de vue des interactions : que j'aie bloqué ou que j'aie été bloqué, il n'y
     * a plus d'échange possible.
     */
    @Query("""
           select case when b.id.blockerId = :moi then b.id.blockedId else b.id.blockerId end
           from UserBlock b
           where (b.id.blockerId = :moi and b.id.blockedId in :autres)
              or (b.id.blockedId = :moi and b.id.blockerId in :autres)
           """)
    List<UUID> findBlockedEitherWayAmong(@Param("moi") UUID moi, @Param("autres") Collection<UUID> autres);

    boolean existsByIdBlockerIdAndIdBlockedId(UUID blockerId, UUID blockedId);

    @Modifying
    @Query("delete from UserBlock b where b.id.blockerId = :blocker and b.id.blockedId = :blocked")
    int deleteLink(@Param("blocker") UUID blocker, @Param("blocked") UUID blocked);
}
