package com.rakire.domain.rakire;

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
public class RakireVoteId implements Serializable {

    @Column(name = "duel_id")
    private UUID duelId;

    @Column(name = "voter_id")
    private UUID voterId;
}
