package com.rakire.domain.user;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "user_blocks")
@Getter @Setter @NoArgsConstructor
public class UserBlock {

    @EmbeddedId
    private UserBlockId id;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public UserBlock(UserBlockId id) {
        this.id = id;
    }
}
