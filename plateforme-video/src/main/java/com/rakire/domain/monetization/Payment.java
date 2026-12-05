package com.rakire.domain.monetization;

import com.rakire.domain.enums.PaymentPurpose;
import com.rakire.domain.enums.PaymentStatus;
import com.rakire.domain.event.TicketType;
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

/** Paiement entrant Mobile Money : achat de pièces ou de billets. */
@Entity
@Table(name = "payments")
@Getter @Setter @NoArgsConstructor
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @JdbcType(PostgreSQLEnumJdbcType.class)
    @Column(nullable = false)
    private PaymentPurpose purpose;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "package_id")
    private CoinPackage coinPackage;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ticket_type_id")
    private TicketType ticketType;

    @Column(nullable = false)
    private int quantity = 1;

    @Column(name = "amount_xof", nullable = false)
    private long amountXof;

    /** 'ORANGE_MONEY', 'MOOV_MONEY'... */
    @Column(nullable = false, length = 30)
    private String provider;

    /** Référence de l'opérateur : unique, garantit qu'un paiement n'est jamais crédité deux fois. */
    @Column(name = "external_ref", unique = true, length = 100)
    private String externalRef;

    @Enumerated(EnumType.STRING)
    @JdbcType(PostgreSQLEnumJdbcType.class)
    @Column(nullable = false)
    private PaymentStatus status = PaymentStatus.PENDING;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    /**
     * Consigne à afficher au payeur, rendue par l'opérateur au lancement.
     *
     * <p>Jamais stockée : elle n'a de sens qu'une fois, dans la réponse à la mutation
     * d'achat. La relire plus tard n'apprendrait rien — le paiement a abouti ou non.
     */
    @Transient
    private String instructions;

    public static Payment forCoins(User user, CoinPackage pkg, String provider) {
        Payment p = new Payment();
        p.user = user;
        p.purpose = PaymentPurpose.COINS;
        p.coinPackage = pkg;
        p.amountXof = pkg.getPriceXof();
        p.provider = provider;
        return p;
    }

    public static Payment forTickets(User user, TicketType type, int quantity, String provider) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("Quantité invalide");
        }
        Payment p = new Payment();
        p.user = user;
        p.purpose = PaymentPurpose.TICKET;
        p.ticketType = type;
        p.quantity = quantity;
        p.amountXof = type.getPriceXof() * quantity;
        p.provider = provider;
        return p;
    }

    public void confirm(String externalRef) {
        if (status != PaymentStatus.PENDING) {
            throw new IllegalStateException("Paiement déjà traité : " + status);
        }
        this.externalRef = externalRef;
        this.status = PaymentStatus.SUCCESS;
        this.confirmedAt = Instant.now();
    }
}
