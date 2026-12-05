package com.rakire.repository;

import com.rakire.domain.video.VideoSubtitle;
import com.rakire.domain.video.VideoSubtitleId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface VideoSubtitleRepository extends JpaRepository<VideoSubtitle, VideoSubtitleId> {

    /** Sous-titres de plusieurs vidéos en une requête (R6). */
    @Query("select s from VideoSubtitle s where s.id.videoId in :videoIds")
    List<VideoSubtitle> findByVideoIds(@Param("videoIds") Collection<UUID> videoIds);
}
