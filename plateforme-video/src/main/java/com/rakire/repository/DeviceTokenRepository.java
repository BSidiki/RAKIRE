package com.rakire.repository;

import com.rakire.domain.notification.DeviceToken;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DeviceTokenRepository extends JpaRepository<DeviceToken, Long> {

    /** Le jeton est unique en base : il identifie un appareil, pas un compte. */
    Optional<DeviceToken> findByToken(String token);

    /** Appareils d'un utilisateur, pour lui envoyer une notification push. */
    List<DeviceToken> findByUserId(UUID userId);
}
