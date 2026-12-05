package com.rakire.repository;

import com.rakire.domain.enums.TargetType;
import com.rakire.domain.moderation.ModerationResult;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ModerationResultRepository extends JpaRepository<ModerationResult, Long> {

    /** Analyses déjà faites sur une cible, la plus récente d'abord. */
    List<ModerationResult> findByTargetTypeAndTargetIdOrderByCreatedAtDesc(
            TargetType targetType, UUID targetId);
}
