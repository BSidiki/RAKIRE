package com.rakire.domain.messaging;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "conversation_members")
@Getter @Setter @NoArgsConstructor
public class ConversationMember {

    @EmbeddedId
    private ConversationMemberId id;

    @Column(name = "last_read_at")
    private Instant lastReadAt;

    @Column(nullable = false)
    private boolean muted = false;

    public ConversationMember(ConversationMemberId id) {
        this.id = id;
    }
}
