package com.rakire.repository;

import com.rakire.domain.notification.NotificationPreference;
import com.rakire.domain.notification.NotificationPreferenceId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface NotificationPreferenceRepository extends JpaRepository<NotificationPreference, NotificationPreferenceId> {

    List<NotificationPreference> findByIdUserId(UUID userId);
}
