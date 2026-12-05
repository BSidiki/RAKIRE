package com.rakire.repository;

import com.rakire.domain.enums.RankingPeriod;
import com.rakire.domain.enums.RankingScope;
import com.rakire.domain.ranking.LeaderboardEntry;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface LeaderboardEntryRepository extends JpaRepository<LeaderboardEntry, Long> {

    /** Ex. : « Top créateurs de Ouaga cette semaine ». */
    List<LeaderboardEntry> findByScopeAndCityIdAndPeriodAndPeriodStartOrderByRankAsc(
            RankingScope scope, Integer cityId, RankingPeriod period, LocalDate periodStart, Pageable page);

    List<LeaderboardEntry> findByScopeAndCountryCodeAndCityIdIsNullAndPeriodAndPeriodStartOrderByRankAsc(
            RankingScope scope, String countryCode, RankingPeriod period, LocalDate periodStart, Pageable page);
}
