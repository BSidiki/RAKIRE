package com.rakire.graphql;

import com.rakire.domain.common.City;
import com.rakire.domain.ranking.LeaderboardEntry;
import com.rakire.domain.user.User;
import com.rakire.service.RankingService;
import org.dataloader.DataLoader;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Champs d'un classement.
 *
 * <p>Une entrée ne porte que des identifiants — la table est réécrite à chaque calcul, y
 * mettre des relations JPA n'aurait pas de sens. Utilisateurs et villes sont donc chargés
 * par lots : un palmarès compte jusqu'à cent places, et les résoudre une par une ferait
 * autant de requêtes (R6).
 */
@Controller
public class RankingFieldsController {

    @SchemaMapping(typeName = "Leaderboard", field = "city")
    public CompletableFuture<City> city(RankingService.Leaderboard leaderboard,
                                        DataLoader<Integer, City> userCities) {
        return leaderboard.cityId() == null
                ? CompletableFuture.completedFuture(null)
                : userCities.load(leaderboard.cityId());
    }

    /** Vide tant que le classement n'a aucune entrée : le pays se déduit de celles-ci. */
    @SchemaMapping(typeName = "Leaderboard", field = "countryCode")
    public String countryCode(RankingService.Leaderboard leaderboard) {
        return leaderboard.countryCode() == null ? "" : leaderboard.countryCode();
    }

    @SchemaMapping(typeName = "LeaderboardEntry", field = "user")
    public CompletableFuture<User> user(LeaderboardEntry entry, DataLoader<UUID, User> usersById) {
        return usersById.load(entry.getUserId());
    }
}
