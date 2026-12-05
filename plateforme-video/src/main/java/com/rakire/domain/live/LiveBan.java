package com.rakire.domain.live;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "live_bans")
@Getter @Setter @NoArgsConstructor
public class LiveBan {

    @EmbeddedId
    private LiveBanId id;

    @Column(name = "banned_by", nullable = false)
    private UUID bannedBy;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
