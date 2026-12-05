package com.rakire.domain.rakire;

import com.rakire.domain.enums.DuelStatus;
import com.rakire.domain.user.User;
import com.rakire.domain.video.Video;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcType;
import org.hibernate.dialect.PostgreSQLEnumJdbcType;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Duel rakiré : n'existe que si l'adversaire l'accepte.
 * Seule l'alliance invoquée est enregistrée, jamais l'appartenance des participants.
 */
@Entity
@Table(name = "rakire_duels")
@Getter @Setter @NoArgsConstructor
public class RakireDuel {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "alliance_id", nullable = false)
    private RakireAlliance alliance;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "challenger_id", nullable = false)
    private User challenger;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "opponent_id", nullable = false)
    private User opponent;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "challenge_video_id")
    private Video challengeVideo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "response_video_id")
    private Video responseVideo;

    @Enumerated(EnumType.STRING)
    @JdbcType(PostgreSQLEnumJdbcType.class)
    @Column(nullable = false)
    private DuelStatus status = DuelStatus.PENDING;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "voting_ends_at")
    private Instant votingEndsAt;

    @Column(name = "challenger_votes", nullable = false)
    private int challengerVotes = 0;

    @Column(name = "opponent_votes", nullable = false)
    private int opponentVotes = 0;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "winner_id")
    private User winner;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "accepted_at")
    private Instant acceptedAt;

    /**
     * Retiré de la circulation sans être effacé.
     *
     * <p>Renseigné quand l'alliance qui l'encadre est suspendue. Le duel disparaît des
     * listes et le vote s'y ferme, mais la ligne demeure : une décision contestée doit
     * pouvoir être réexaminée sur pièces.
     */
    @Column(name = "hidden_at")
    private Instant hiddenAt;

    /**
     * Accepte le défi : c'est ici que le duel se met à exister.
     *
     * <p>Tant que l'adversaire n'a pas accepté, il n'y a pas de duel — règle 4.1. Une
     * taquinerie publique sans cet accord relève du contenu offensant, pas de la rakiré.
     *
     * <p>L'instant est fourni par l'appelant plutôt que lu ici : les délais d'expiration se
     * vérifient alors en test sans attendre réellement deux jours.
     */
    public void accept(Instant maintenant, Duration votingDuration) {
        requireStatus(DuelStatus.PENDING);
        if (maintenant.isAfter(expiresAt)) {
            this.status = DuelStatus.EXPIRED;
            throw new IllegalStateException("L'invitation au duel a expiré");
        }
        this.status = DuelStatus.ACTIVE;
        this.acceptedAt = maintenant;
        this.votingEndsAt = maintenant.plus(votingDuration);
    }

    public void decline() {
        requireStatus(DuelStatus.PENDING);
        this.status = DuelStatus.DECLINED;
    }

    /** Clôture le vote ; en cas d'égalité, pas de gagnant. */
    public void finish() {
        requireStatus(DuelStatus.ACTIVE);
        this.status = DuelStatus.FINISHED;
        if (challengerVotes > opponentVotes) {
            this.winner = challenger;
        } else if (opponentVotes > challengerVotes) {
            this.winner = opponent;
        }
    }

    private void requireStatus(DuelStatus expected) {
        if (status != expected) {
            throw new IllegalStateException("Statut attendu " + expected + ", actuel " + status);
        }
    }
}
