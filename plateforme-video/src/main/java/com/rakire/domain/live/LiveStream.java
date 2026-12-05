package com.rakire.domain.live;

import com.rakire.domain.common.City;
import com.rakire.domain.enums.LiveStatus;
import com.rakire.domain.rakire.RakireDuel;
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
@Table(name = "live_streams")
@Getter @Setter @NoArgsConstructor
public class LiveStream {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "host_id", nullable = false)
    private User host;

    @Column(length = 150)
    private String title;

    @Enumerated(EnumType.STRING)
    @JdbcType(PostgreSQLEnumJdbcType.class)
    @Column(nullable = false)
    private LiveStatus status = LiveStatus.SCHEDULED;

    /** Hash de la clé de diffusion (SHA-256) ; la clé en clair n'est montrée qu'une fois à l'hôte. */
    @Column(name = "stream_key_hash", nullable = false, length = 128)
    private String streamKeyHash;

    /** Chemin du flux sur le serveur de diffusion ; nul tant qu'aucune image n'est arrivée. */
    @Column(name = "playback_key")
    private String playbackKey;

    /** Moment où le flux de l'hôte s'est interrompu ; nul tant que le signal passe (V10). */
    @Column(name = "signal_lost_at")
    private Instant signalLostAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "rakire_duel_id")
    private RakireDuel rakireDuel;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "city_id")
    private City city;

    @Column(name = "scheduled_at")
    private Instant scheduledAt;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    @Column(name = "peak_viewers", nullable = false)
    private int peakViewers = 0;

    @Column(name = "gift_total_xof", nullable = false)
    private long giftTotalXof = 0;

    @Column(name = "recording_key")
    private String recordingKey;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public void start() {
        this.status = LiveStatus.LIVE;
        this.startedAt = Instant.now();
    }

    public void end() {
        this.status = LiveStatus.ENDED;
        this.endedAt = Instant.now();
    }

    /** Arrêt forcé par la modération. */
    public void terminate() {
        this.status = LiveStatus.TERMINATED;
        this.endedAt = Instant.now();
    }
}
