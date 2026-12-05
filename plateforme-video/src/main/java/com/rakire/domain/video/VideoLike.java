package com.rakire.domain.video;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

/** Table "likes" (nommée VideoLike pour éviter le mot-clé SQL LIKE côté JPQL). */
@Entity
@Table(name = "likes")
@Getter @Setter @NoArgsConstructor
public class VideoLike {

    @EmbeddedId
    private VideoLikeId id;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public VideoLike(VideoLikeId id) {
        this.id = id;
    }
}
