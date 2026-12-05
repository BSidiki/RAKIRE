package com.rakire.repository;

import com.rakire.domain.video.VideoHashtag;
import com.rakire.domain.video.VideoHashtagId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface VideoHashtagRepository extends JpaRepository<VideoHashtag, VideoHashtagId> {

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from VideoHashtag vh where vh.id.videoId = :videoId")
    int deleteByIdVideoId(@Param("videoId") UUID videoId);

    /** Hashtags de plusieurs vidéos en une requête (R6 : jamais une requête par vidéo). */
    @Query("""
           select vh.id.videoId, h.tag
           from VideoHashtag vh join Hashtag h on h.id = vh.id.hashtagId
           where vh.id.videoId in :videoIds
           """)
    List<Object[]> findTagsFor(@Param("videoIds") Collection<UUID> videoIds);
}
