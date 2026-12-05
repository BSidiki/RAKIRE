package com.rakire.domain.monetization;

import com.rakire.domain.user.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

/**
 * Soldes de l'utilisateur. Toute modification doit s'accompagner d'une écriture
 * dans ledger_entries, dans la même transaction.
 */
@Entity
@Table(name = "wallets")
@Getter @Setter @NoArgsConstructor
public class Wallet {

    @Id
    @Column(name = "user_id")
    private UUID userId;

    @OneToOne(fetch = FetchType.LAZY)
    @MapsId
    @JoinColumn(name = "user_id")
    private User user;

    @Column(name = "coin_balance", nullable = false)
    private long coinBalance = 0;

    @Column(name = "earnings_xof", nullable = false)
    private long earningsXof = 0;

    /** Verrou optimiste : empêche deux débits concurrents de s'écraser. */
    @Version
    @Column(nullable = false)
    private int version;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public Wallet(User user) {
        this.user = user;
    }

    public void creditCoins(long coins) {
        requirePositive(coins);
        this.coinBalance += coins;
    }

    public void debitCoins(long coins) {
        requirePositive(coins);
        if (coinBalance < coins) {
            throw new IllegalStateException("Solde de pièces insuffisant");
        }
        this.coinBalance -= coins;
    }

    public void creditEarnings(long xof) {
        requirePositive(xof);
        this.earningsXof += xof;
    }

    public void debitEarnings(long xof) {
        requirePositive(xof);
        if (earningsXof < xof) {
            throw new IllegalStateException("Gains insuffisants pour ce retrait");
        }
        this.earningsXof -= xof;
    }

    private static void requirePositive(long amount) {
        if (amount <= 0) {
            throw new IllegalArgumentException("Le montant doit être strictement positif");
        }
    }
}
