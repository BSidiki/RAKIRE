package com.rakire.graphql;

import com.rakire.domain.enums.RankingPeriod;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.service.RankingService;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

import java.time.LocalDate;

/** Classements par ville et par pays. Publics : un palmarès est fait pour être montré. */
@Controller
public class RankingController {

    private static final int MAX_PLACES = 100;

    private final RankingService classements;

    public RankingController(RankingService classements) {
        this.classements = classements;
    }

    /** Public. Sans {@code periodStart}, la période en cours. */
    @QueryMapping
    public RankingService.Leaderboard cityLeaderboard(@Argument Integer cityId,
                                                      @Argument RankingPeriod period,
                                                      @Argument LocalDate periodStart,
                                                      @Argument Integer first) {
        return classements.parVille(cityId, periode(period), periodStart, taille(first));
    }

    /** Public. */
    @QueryMapping
    public RankingService.Leaderboard countryLeaderboard(@Argument String countryCode,
                                                         @Argument RankingPeriod period,
                                                         @Argument LocalDate periodStart,
                                                         @Argument Integer first) {
        return classements.parPays(countryCode, periode(period), periodStart, taille(first));
    }

    private static RankingPeriod periode(RankingPeriod period) {
        return period == null ? RankingPeriod.WEEK : period;
    }

    private static int taille(Integer first) {
        if (first == null) {
            return 50;
        }
        if (first <= 0) {
            throw new ApiException(ErrorCode.VALIDATION, "Le nombre d'éléments demandé doit être positif");
        }
        return Math.min(first, MAX_PLACES);
    }
}
