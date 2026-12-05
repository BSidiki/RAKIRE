package com.rakire.domain.rakire;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Groupe du catalogue culturel. Jamais rattaché à un utilisateur. */
@Entity
@Table(name = "rakire_groups")
@Getter @Setter @NoArgsConstructor
public class RakireGroup {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false, length = 60)
    private String name;

    @Column(name = "country_code", nullable = false, length = 2)
    private String countryCode;

    /**
     * Nature du groupe : ethnie, patronyme ou localité.
     *
     * <p>Qualifie une entrée du catalogue, jamais une personne — aucun utilisateur
     * n'est rattaché à un groupe (règle 4.1).
     */
    @jakarta.persistence.Enumerated(jakarta.persistence.EnumType.STRING)
    @org.hibernate.annotations.JdbcType(org.hibernate.dialect.PostgreSQLEnumJdbcType.class)
    @Column(nullable = false)
    private com.rakire.domain.enums.RakireGroupType type =
            com.rakire.domain.enums.RakireGroupType.ETHNIE;
}
