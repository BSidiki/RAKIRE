package com.rakire.domain.monetization;

import com.rakire.domain.enums.LedgerKind;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcType;
import org.hibernate.dialect.PostgreSQLEnumJdbcType;

import java.time.Instant;
import java.util.UUID;

/** Grand livre append-only : aucune mise à jour possible (@Immutable, pas de setters). */
@Entity
@Immutable
@Table(name = "ledger_entries")
@Getter @NoArgsConstructor
public class LedgerEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @JdbcType(PostgreSQLEnumJdbcType.class)
    @Column(nullable = false, updatable = false)
    private LedgerKind kind;

    @Column(name = "coins_delta", nullable = false, updatable = false)
    private long coinsDelta;

    @Column(name = "xof_delta", nullable = false, updatable = false)
    private long xofDelta;

    /** Identifiant du paiement, de l'envoi de cadeau, du billet ou du retrait concerné. */
    @Column(name = "reference_id", updatable = false)
    private UUID referenceId;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public LedgerEntry(UUID userId, LedgerKind kind, long coinsDelta, long xofDelta, UUID referenceId) {
        this.userId = userId;
        this.kind = kind;
        this.coinsDelta = coinsDelta;
        this.xofDelta = xofDelta;
        this.referenceId = referenceId;
    }
}
