package com.rakire.domain.monetization;

import com.rakire.domain.enums.PayoutStatus;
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

/** Retrait des gains d'un créateur vers son compte Mobile Money. */
@Entity
@Table(name = "payouts")
@Getter @Setter @NoArgsConstructor
public class Payout {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "amount_xof", nullable = false)
    private long amountXof;

    @Column(nullable = false, length = 30)
    private String provider;

    @Column(nullable = false, length = 20)
    private String phone;

    @Column(name = "external_ref", unique = true, length = 100)
    private String externalRef;

    @Enumerated(EnumType.STRING)
    @JdbcType(PostgreSQLEnumJdbcType.class)
    @Column(nullable = false)
    private PayoutStatus status = PayoutStatus.REQUESTED;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "processed_at")
    private Instant processedAt;
}
