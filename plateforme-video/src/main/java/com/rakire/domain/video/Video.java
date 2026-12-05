package com.rakire.domain.video;

import com.rakire.domain.common.City;
import com.rakire.domain.enums.RemixType;
import com.rakire.domain.enums.VideoRejectionReason;
import com.rakire.domain.enums.VideoStatus;
import com.rakire.domain.enums.VideoVisibility;
import com.rakire.domain.event.Event;
import com.rakire.domain.sound.Sound;
import com.rakire.domain.user.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcType;
import org.hibernate.dialect.PostgreSQLEnumJdbcType;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "videos")
@Getter @Setter @NoArgsConstructor
public class Video {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "author_id", nullable = false)
    private User author;

    @Column(length = 500)
    private String caption;

    @Column(length = 10)
    private String language;

    @Column(name = "duration_ms")
    private Integer durationMs;

    @Enumerated(EnumType.STRING)
    @JdbcType(PostgreSQLEnumJdbcType.class)
    @Column(nullable = false)
    private VideoStatus status = VideoStatus.UPLOADING;

    @Enumerated(EnumType.STRING)
    @JdbcType(PostgreSQLEnumJdbcType.class)
    @Column(nullable = false)
    private VideoVisibility visibility = VideoVisibility.PUBLIC;

    /**
     * Motif d'un refus technique du traitement ; null sinon, y compris pour une vidéo
     * masquée par la modération. Montré à l'auteur seul.
     */
    @Enumerated(EnumType.STRING)
    @JdbcType(PostgreSQLEnumJdbcType.class)
    @Column(name = "rejection_reason")
    private VideoRejectionReason rejectionReason;

    @Column(name = "original_key", nullable = false)
    private String originalKey;

    @Column(name = "thumbnail_key")
    private String thumbnailKey;

    @Column(columnDefinition = "text")
    private String transcript;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sound_id")
    private Sound sound;

    @Column(name = "sound_start_ms", nullable = false)
    private int soundStartMs = 0;

    /** Vidéo d'origine pour un duo, un stitch ou une réponse rakiré. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_video_id")
    private Video parentVideo;

    @Enumerated(EnumType.STRING)
    @JdbcType(PostgreSQLEnumJdbcType.class)
    @Column(name = "remix")
    private RemixType remix;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "event_id")
    private Event event;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "city_id")
    private City city;

    // Compteurs dénormalisés : incrémentés dans Redis, synchronisés périodiquement
    @Column(name = "view_count", nullable = false)
    private long viewCount = 0;

    @Column(name = "like_count", nullable = false)
    private int likeCount = 0;

    @Column(name = "comment_count", nullable = false)
    private int commentCount = 0;

    @Column(name = "share_count", nullable = false)
    private int shareCount = 0;

    @Column(name = "gift_total_xof", nullable = false)
    private long giftTotalXof = 0;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "published_at")
    private Instant publishedAt;

    /**
     * Score de classement dans le fil « Pour toi », recalculé périodiquement.
     *
     * <p>Matérialisé parce qu'un score calculé à la lecture ne peut pas être indexé : le
     * fil trierait alors tout le mois à chaque page (R24). Écrit à la publication puis
     * rafraîchi par {@code FeedScoreJob} ; jamais renseigné à la main.
     */
    @Column(name = "feed_score", nullable = false)
    private double feedScore = 0;

    @Column(name = "feed_scored_at")
    private Instant feedScoredAt;

    /** Rattache la vidéo à une vidéo parente (la contrainte SQL exige les deux champs ensemble). */
    public void setRemixOf(Video parent, RemixType type) {
        if ((parent == null) != (type == null)) {
            throw new IllegalArgumentException("parentVideo et remix doivent être renseignés ensemble");
        }
        this.parentVideo = parent;
        this.remix = type;
    }

    public void publish() {
        this.status = VideoStatus.PUBLISHED;
        this.publishedAt = Instant.now();
    }
}
