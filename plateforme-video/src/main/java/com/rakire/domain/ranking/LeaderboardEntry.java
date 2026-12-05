package com.rakire.domain.ranking;

import com.rakire.domain.enums.RankingPeriod;
import com.rakire.domain.enums.RankingScope;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcType;
import org.hibernate.dialect.PostgreSQLEnumJdbcType;

import java.time.LocalDate;
import java.util.UUID;

/** Écrit par un job périodique ; en lecture seule pour l'API. */
@Entity
@Table(name = "leaderboard_entries")
@Getter @Setter @NoArgsConstructor
public class LeaderboardEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @JdbcType(PostgreSQLEnumJdbcType.class)
    @Column(nullable = false)
    private RankingScope scope;

    /** Obligatoire si scope = CITY, nul si scope = COUNTRY. */
    @Column(name = "city_id")
    private Integer cityId;

    @Column(name = "country_code", nullable = false, length = 2)
    private String countryCode;

    @Enumerated(EnumType.STRING)
    @JdbcType(PostgreSQLEnumJdbcType.class)
    @Column(nullable = false)
    private RankingPeriod period;

    @Column(name = "period_start", nullable = false)
    private LocalDate periodStart;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "rank", nullable = false)
    private int rank;

    @Column(nullable = false)
    private long score;
}
