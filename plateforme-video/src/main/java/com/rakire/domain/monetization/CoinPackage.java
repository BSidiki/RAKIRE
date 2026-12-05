package com.rakire.domain.monetization;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "coin_packages")
@Getter @Setter @NoArgsConstructor
public class CoinPackage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false)
    private int coins;

    @Column(name = "price_xof", nullable = false)
    private long priceXof;

    @Column(nullable = false)
    private boolean active = true;
}
