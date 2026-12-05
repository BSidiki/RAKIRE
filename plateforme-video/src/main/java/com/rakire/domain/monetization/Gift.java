package com.rakire.domain.monetization;

import com.rakire.domain.enums.GiftCategory;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcType;
import org.hibernate.dialect.PostgreSQLEnumJdbcType;

@Entity
@Table(name = "gifts")
@Getter @Setter @NoArgsConstructor
public class Gift {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false, length = 50)
    private String name;

    @Column(name = "icon_key", nullable = false)
    private String iconKey;

    /** RAKIRE : cadeaux « de réconciliation » propres aux duels. */
    @Enumerated(EnumType.STRING)
    @JdbcType(PostgreSQLEnumJdbcType.class)
    @Column(nullable = false)
    private GiftCategory category = GiftCategory.STANDARD;

    @Column(name = "coin_cost", nullable = false)
    private int coinCost;

    /** Part reversée au créateur, en XOF. */
    @Column(name = "creator_xof", nullable = false)
    private long creatorXof;

    @Column(nullable = false)
    private boolean active = true;
}
