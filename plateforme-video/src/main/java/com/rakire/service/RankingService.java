package com.rakire.service;

import com.rakire.domain.enums.RankingPeriod;
import com.rakire.domain.enums.RankingScope;
import com.rakire.domain.ranking.LeaderboardEntry;
import com.rakire.repository.LeaderboardEntryRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

/** Lecture des classements calculés par {@link RankingJob}. */
@Service
public class RankingService {

    private final LeaderboardEntryRepository entries;
    private final Clock clock;

    public RankingService(LeaderboardEntryRepository entries, Clock clock) {
        this.entries = entries;
        this.clock = clock;
    }

    /**
     * Un classement.
     *
     * @param entries liste éventuellement vide : une période sans activité, ou pas encore
     *                calculée, n'est pas une erreur
     */
    public record Leaderboard(RankingScope scope, RankingPeriod period, LocalDate periodStart,
                              Integer cityId, String countryCode, List<LeaderboardEntry> entries) {}

    @Transactional(readOnly = true)
    public Leaderboard parVille(Integer cityId, RankingPeriod periode, LocalDate debut, int taille) {
        LocalDate periodeRetenue = debut == null ? periodeEnCours(periode) : debut;
        List<LeaderboardEntry> trouvees =
                entries.findByScopeAndCityIdAndPeriodAndPeriodStartOrderByRankAsc(
                        RankingScope.CITY, cityId, periode, periodeRetenue, PageRequest.of(0, taille));

        // Le code pays vient des entrées : sans entrée, il n'y a rien à en dire.
        String pays = trouvees.isEmpty() ? null : trouvees.get(0).getCountryCode();
        return new Leaderboard(RankingScope.CITY, periode, periodeRetenue, cityId, pays, trouvees);
    }

    @Transactional(readOnly = true)
    public Leaderboard parPays(String countryCode, RankingPeriod periode, LocalDate debut, int taille) {
        LocalDate periodeRetenue = debut == null ? periodeEnCours(periode) : debut;
        List<LeaderboardEntry> trouvees =
                entries.findByScopeAndCountryCodeAndCityIdIsNullAndPeriodAndPeriodStartOrderByRankAsc(
                        RankingScope.COUNTRY, countryCode, periode, periodeRetenue,
                        PageRequest.of(0, taille));
        return new Leaderboard(RankingScope.COUNTRY, periode, periodeRetenue, null,
                countryCode, trouvees);
    }

    private LocalDate periodeEnCours(RankingPeriod periode) {
        return RankingJob.debutDe(periode, LocalDate.now(clock.withZone(ZoneOffset.UTC)));
    }
}
