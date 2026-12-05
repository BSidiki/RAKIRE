package com.rakire.domain.sound;

import com.rakire.domain.enums.ContentStatus;
import com.rakire.domain.enums.SoundSource;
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
@Table(name = "sounds")
@Getter @Setter @NoArgsConstructor
public class Sound {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_id")
    private User owner;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(name = "artist_name", length = 120)
    private String artistName;

    @Column(name = "audio_key", nullable = false)
    private String audioKey;

    @Column(name = "duration_ms", nullable = false)
    private int durationMs;

    @Enumerated(EnumType.STRING)
    @JdbcType(PostgreSQLEnumJdbcType.class)
    @Column(nullable = false)
    private SoundSource source = SoundSource.ORIGINAL;

    @Column(name = "license_ref", length = 100)
    private String licenseRef;

    @Enumerated(EnumType.STRING)
    @JdbcType(PostgreSQLEnumJdbcType.class)
    @Column(nullable = false)
    private ContentStatus status = ContentStatus.VISIBLE;

    @Column(name = "use_count", nullable = false)
    private int useCount = 0;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
