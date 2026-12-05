package com.rakire.domain.rakire;

import com.rakire.domain.enums.AllianceEventAction;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcType;
import org.hibernate.dialect.PostgreSQLEnumJdbcType;

import java.time.Instant;
import java.util.UUID;

/**
 * Journal des décisions prises sur une alliance : qui, quand, quoi, pourquoi.
 *
 * <p>En ajout seul, comme le grand livre. On ne réécrit pas l'historique d'une décision
 * culturelle : une alliance suspendue puis réactivée doit laisser voir les deux.
 */
@Entity
@Table(name = "rakire_alliance_events")
@Getter @Setter @NoArgsConstructor
public class AllianceEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "alliance_id", nullable = false)
    private Integer allianceId;

    /** Nul si le modérateur a depuis quitté la plateforme : la décision, elle, demeure. */
    @Column(name = "actor_id")
    private UUID actorId;

    @Enumerated(EnumType.STRING)
    @JdbcType(PostgreSQLEnumJdbcType.class)
    @Column(nullable = false)
    private AllianceEventAction action;

    @Column(columnDefinition = "text")
    private String reason;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
