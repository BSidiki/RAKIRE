package com.rakire.domain.video;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.UUID;

@Embeddable
@Getter @NoArgsConstructor @AllArgsConstructor @EqualsAndHashCode
public class VideoLikeId implements Serializable {

    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "video_id")
    private UUID videoId;
}
