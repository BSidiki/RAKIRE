package com.rakire.domain.rakire;

import com.rakire.domain.enums.SuggestionStatus;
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
 * Proposition d'alliance venue de la communauté.
 *
 * <p>Les groupes cités n'existent pas forcément au catalogue : on garde donc des
 * <strong>noms</strong> et non des clés étrangères. C'est tout l'intérêt d'une proposition
 * — signaler une alliance qu'on ne connaît pas encore.
 *
 * <p>Elle n'est <strong>jamais publiée automatiquement</strong>. L'accepter la retient ;
 * un modérateur crée ensuite l'alliance à la main, avec ses sources.
 */
@Entity
@Table(name = "rakire_alliance_suggestions")
@Getter @Setter @NoArgsConstructor
public class AllianceSuggestion {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /**
     * Visible du seul comité.
     *
     * <p>Proposer une alliance n'est pas en déclarer l'appartenance — on peut proposer
     * celle de ses voisins. Mais rapprocher un auteur de deux noms de groupes laisserait
     * deviner ce que la règle 4.1 protège : aucun champ GraphQL ne le rend hors du comité
     * (R43).
     */
    @Column(name = "suggested_by")
    private UUID suggestedBy;

    @Column(name = "group_a_name", nullable = false, length = 60)
    private String groupAName;

    @Column(name = "group_b_name", nullable = false, length = 60)
    private String groupBName;

    @Column(length = 300)
    private String description;

    @Column(columnDefinition = "text")
    private String sources;

    @Enumerated(EnumType.STRING)
    @JdbcType(PostgreSQLEnumJdbcType.class)
    @Column(nullable = false)
    private SuggestionStatus status = SuggestionStatus.PENDING;

    @Column(name = "reviewed_by")
    private UUID reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "review_note", columnDefinition = "text")
    private String reviewNote;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
