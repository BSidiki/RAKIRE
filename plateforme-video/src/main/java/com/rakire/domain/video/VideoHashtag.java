package com.rakire.domain.video;

import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "video_hashtags")
@Getter @NoArgsConstructor @AllArgsConstructor
public class VideoHashtag {

    @EmbeddedId
    private VideoHashtagId id;
}
