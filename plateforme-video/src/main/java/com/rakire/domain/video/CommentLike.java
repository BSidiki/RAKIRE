package com.rakire.domain.video;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

/** Un « j'aime » sur un commentaire. La clé primaire rend l'opération idempotente. */
@Entity
@Table(name = "comment_likes")
@Getter @Setter @NoArgsConstructor
public class CommentLike {

    @EmbeddedId
    private CommentLikeId id;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public CommentLike(CommentLikeId id) {
        this.id = id;
    }
}
