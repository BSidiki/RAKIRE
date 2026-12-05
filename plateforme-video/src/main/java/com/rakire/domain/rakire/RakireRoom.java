package com.rakire.domain.rakire;

import com.rakire.domain.enums.RakireRoomStatus;
import com.rakire.domain.user.User;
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
 * Un salon rakiré : deux hôtes, un de chaque côté d'une alliance, et un modérateur de la
 * plateforme, en vidéo et en son par LiveKit.
 *
 * <p><strong>R46</strong> : l'entité connaît qui propose et qui est invité, jamais de quel
 * côté de l'alliance chacun se tient. Le côté est choisi en entrant et ne vit qu'en mémoire,
 * le temps du salon (règle 4.1). N'ajoutez jamais de champ qui le retiendrait.
 */
@Entity
@Table(name = "rakire_rooms")
@Getter @Setter @NoArgsConstructor
public class RakireRoom {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "alliance_id", nullable = false)
    private RakireAlliance alliance;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "proposer_id", nullable = false)
    private User proposer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invitee_id", nullable = false)
    private User invitee;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "moderator_id")
    private User moderator;

    @Column(length = 150)
    private String title;

    @Enumerated(EnumType.STRING)
    @JdbcType(PostgreSQLEnumJdbcType.class)
    @Column(nullable = false)
    private RakireRoomStatus status = RakireRoomStatus.PROPOSED;

    @Column(name = "scheduled_at", nullable = false)
    private Instant scheduledAt;

    @Column(name = "invitation_expires_at", nullable = false)
    private Instant invitationExpiresAt;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    @Column(name = "peak_viewers", nullable = false)
    private int peakViewers = 0;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Le nom du salon côté LiveKit. Dérivé, jamais saisi : personne ne choisit où il entre. */
    public String livekitRoomName() {
        return "rakire-room-" + id;
    }

    public boolean estHote(UUID userId) {
        return proposer.getId().equals(userId) || invitee.getId().equals(userId);
    }

    public boolean estModerateur(UUID userId) {
        return moderator != null && moderator.getId().equals(userId);
    }

    /** L'invité consent. Refusé une fois l'invitation close : on ne revient pas en arrière. */
    public void accept(Instant maintenant) {
        exigerLeStatut(RakireRoomStatus.PROPOSED);
        if (!maintenant.isBefore(invitationExpiresAt)) {
            throw new IllegalStateException("Invitation expirée");
        }
        status = RakireRoomStatus.ACCEPTED;
    }

    public void decline() {
        exigerLeStatut(RakireRoomStatus.PROPOSED);
        status = RakireRoomStatus.DECLINED;
    }

    /** Un modérateur prend le salon en charge ; un seul, et avant l'ouverture. */
    public void assignModerator(User moderateur) {
        exigerLeStatut(RakireRoomStatus.ACCEPTED);
        if (moderator != null) {
            throw new IllegalStateException("Salon déjà pris en charge");
        }
        if (estHote(moderateur.getId())) {
            throw new IllegalStateException("Un hôte ne se modère pas lui-même");
        }
        moderator = moderateur;
    }

    /** Le modérateur ouvre le salon au public. */
    public void open(Instant maintenant) {
        exigerLeStatut(RakireRoomStatus.ACCEPTED);
        if (moderator == null) {
            throw new IllegalStateException("Pas de modérateur");
        }
        status = RakireRoomStatus.LIVE;
        startedAt = maintenant;
    }

    public void close(Instant maintenant) {
        exigerLeStatut(RakireRoomStatus.LIVE);
        status = RakireRoomStatus.ENDED;
        endedAt = maintenant;
    }

    /** Annulation avant l'ouverture : par son auteur, ou par la suspension de l'alliance. */
    public void cancel() {
        if (status != RakireRoomStatus.PROPOSED && status != RakireRoomStatus.ACCEPTED) {
            throw new IllegalStateException("Salon déjà ouvert ou clos");
        }
        status = RakireRoomStatus.CANCELLED;
    }

    private void exigerLeStatut(RakireRoomStatus attendu) {
        if (status != attendu) {
            throw new IllegalStateException("Statut " + status + ", attendu " + attendu);
        }
    }
}
