package com.rakire.repository;

import com.rakire.domain.video.VideoRendition;
import com.rakire.domain.video.VideoRenditionId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface VideoRenditionRepository extends JpaRepository<VideoRendition, VideoRenditionId> {

    /** Qualités de plusieurs vidéos en une requête (R6). */
    @Query("select r from VideoRendition r where r.id.videoId in :videoIds")
    List<VideoRendition> findByVideoIds(@Param("videoIds") Collection<UUID> videoIds);
}
