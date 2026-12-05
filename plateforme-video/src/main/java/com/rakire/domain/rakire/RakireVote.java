package com.rakire.domain.rakire;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

/** Un seul vote par spectateur et par duel (clé primaire composite). */
@Entity
@Table(name = "rakire_votes")
@Getter @Setter @NoArgsConstructor
public class RakireVote {

    @EmbeddedId
    private RakireVoteId id;

    @Column(name = "voted_for_id", nullable = false)
    private UUID votedForId;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
