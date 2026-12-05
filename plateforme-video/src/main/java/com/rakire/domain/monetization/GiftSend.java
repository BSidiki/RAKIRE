package com.rakire.domain.monetization;

import com.rakire.domain.user.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "gift_sends")
@Getter @Setter @NoArgsConstructor
public class GiftSend {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sender_id", nullable = false)
    private User sender;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "receiver_id", nullable = false)
    private User receiver;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "gift_id", nullable = false)
    private Gift gift;

    // Contexte de l'envoi (une vidéo, un live ou un duel)
    @Column(name = "video_id")
    private UUID videoId;

    @Column(name = "live_id")
    private UUID liveId;

    @Column(name = "duel_id")
    private UUID duelId;

    @Column(nullable = false)
    private int quantity = 1;

    @Column(name = "coins_spent", nullable = false)
    private long coinsSpent;

    @Column(name = "creator_xof", nullable = false)
    private long creatorXof;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Montants figés au moment de l'envoi (le prix du cadeau peut changer ensuite). */
    public static GiftSend of(User sender, User receiver, Gift gift, int quantity) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("Quantité invalide");
        }
        if (sender.getId().equals(receiver.getId())) {
            throw new IllegalArgumentException("Impossible de s'envoyer un cadeau à soi-même");
        }
        GiftSend gs = new GiftSend();
        gs.sender = sender;
        gs.receiver = receiver;
        gs.gift = gift;
        gs.quantity = quantity;
        gs.coinsSpent = (long) gift.getCoinCost() * quantity;
        gs.creatorXof = gift.getCreatorXof() * quantity;
        return gs;
    }
}
