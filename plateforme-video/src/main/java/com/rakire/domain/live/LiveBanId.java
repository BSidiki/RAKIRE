package com.rakire.domain.live;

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
public class LiveBanId implements Serializable {

    @Column(name = "live_id")
    private UUID liveId;

    @Column(name = "user_id")
    private UUID userId;
}
