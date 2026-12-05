package com.rakire.domain.video;

import com.rakire.domain.enums.SubtitleSource;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcType;
import org.hibernate.dialect.PostgreSQLEnumJdbcType;

import java.time.Instant;

@Entity
@Table(name = "video_subtitles")
@Getter @Setter @NoArgsConstructor
public class VideoSubtitle {

    @EmbeddedId
    private VideoSubtitleId id;

    @Column(name = "vtt_key", nullable = false)
    private String vttKey;

    @Enumerated(EnumType.STRING)
    @JdbcType(PostgreSQLEnumJdbcType.class)
    @Column(nullable = false)
    private SubtitleSource source = SubtitleSource.AUTO;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
