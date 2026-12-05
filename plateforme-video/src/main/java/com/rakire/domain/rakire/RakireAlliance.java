package com.rakire.domain.rakire;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Alliance de parenté à plaisanterie reconnue, validée par des modérateurs locaux. */
@Entity
@Table(name = "rakire_alliances")
@Getter @Setter @NoArgsConstructor
public class RakireAlliance {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    /** Toujours l'identifiant le plus petit (contrainte CHECK group_a_id < group_b_id). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "group_a_id", nullable = false)
    private RakireGroup groupA;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "group_b_id", nullable = false)
    private RakireGroup groupB;

    @Column(length = 300)
    private String description;

    /** Une alliance naît inactive et le reste jusqu'à validation explicite. */
    @Column(nullable = false)
    private boolean active = false;

    /** D'où vient l'alliance : sans provenance, ce n'est qu'une affirmation. */
    @Column(columnDefinition = "text")
    private String sources;

    /** Ce que l'alliance ne couvre pas. Public : on doit le savoir avant de publier. */
    @Column(name = "forbidden_topics", columnDefinition = "text")
    private String forbiddenTopics;

    @Column(name = "validated_by")
    private java.util.UUID validatedBy;

    @Column(name = "validated_at")
    private java.time.Instant validatedAt;

    @Column(name = "suspended_reason", columnDefinition = "text")
    private String suspendedReason;

    /** Ordonne automatiquement les deux groupes pour respecter la contrainte SQL. */
    public void setGroups(RakireGroup g1, RakireGroup g2) {
        if (g1.getId().equals(g2.getId())) {
            throw new IllegalArgumentException("Une alliance relie deux groupes différents");
        }
        boolean ordered = g1.getId() < g2.getId();
        this.groupA = ordered ? g1 : g2;
        this.groupB = ordered ? g2 : g1;
    }
}
