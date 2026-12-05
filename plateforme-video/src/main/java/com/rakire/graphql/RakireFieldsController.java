package com.rakire.graphql;

import com.rakire.domain.rakire.RakireAlliance;
import com.rakire.domain.rakire.RakireDuel;
import com.rakire.domain.user.User;
import com.rakire.domain.video.Video;
import org.dataloader.DataLoader;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Controller;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Champs d'un duel qui sont des relations paresseuses.
 *
 * <p>{@code open-in-view} est désactivé : aucune de ces relations ne peut être suivie
 * depuis un {@code @SchemaMapping}, et les résoudre une par une ferait six requêtes par
 * duel (R6). Lire l'identifiant d'un mandataire Hibernate n'ouvre pas de session — il le
 * connaît sans charger la ligne — ce qui suffit à alimenter les chargeurs.
 */
@Controller
public class RakireFieldsController {

    @SchemaMapping(typeName = "RakireDuel", field = "alliance")
    public CompletableFuture<RakireAlliance> alliance(RakireDuel duel,
                                                      DataLoader<Integer, RakireAlliance> alliancesById) {
        return alliancesById.load(duel.getAlliance().getId());
    }

    @SchemaMapping(typeName = "RakireDuel", field = "challenger")
    public CompletableFuture<User> challenger(RakireDuel duel, DataLoader<UUID, User> usersById) {
        return usersById.load(duel.getChallenger().getId());
    }

    @SchemaMapping(typeName = "RakireDuel", field = "opponent")
    public CompletableFuture<User> opponent(RakireDuel duel, DataLoader<UUID, User> usersById) {
        return usersById.load(duel.getOpponent().getId());
    }

    @SchemaMapping(typeName = "RakireDuel", field = "winner")
    public CompletableFuture<User> winner(RakireDuel duel, DataLoader<UUID, User> usersById) {
        return duel.getWinner() == null
                ? CompletableFuture.completedFuture(null)
                : usersById.load(duel.getWinner().getId());
    }

    @SchemaMapping(typeName = "RakireDuel", field = "challengeVideo")
    public CompletableFuture<Video> challengeVideo(RakireDuel duel,
                                                   DataLoader<UUID, Video> videosById) {
        return duel.getChallengeVideo() == null
                ? CompletableFuture.completedFuture(null)
                : videosById.load(duel.getChallengeVideo().getId());
    }

    @SchemaMapping(typeName = "RakireDuel", field = "responseVideo")
    public CompletableFuture<Video> responseVideo(RakireDuel duel,
                                                  DataLoader<UUID, Video> videosById) {
        return duel.getResponseVideo() == null
                ? CompletableFuture.completedFuture(null)
                : videosById.load(duel.getResponseVideo().getId());
    }

    /**
     * Participant pour lequel le spectateur a voté, s'il a voté.
     *
     * <p>Champ dépendant du visiteur, donc résolu par un {@code DataLoader} : sur une page
     * de duels il ajouterait sinon une requête par duel, alors que le spectateur est le
     * même partout.
     */
    @SchemaMapping(typeName = "RakireDuel", field = "myVote")
    public CompletableFuture<User> myVote(RakireDuel duel, @AuthenticationPrincipal Jwt jwt,
                                          DataLoader<RakireLoaderConfig.VoteKey, UUID> duelMyVote,
                                          DataLoader<UUID, User> usersById) {
        UUID moi = jwt == null ? null : UUID.fromString(jwt.getSubject());
        if (moi == null) {
            return CompletableFuture.completedFuture(null);
        }
        return duelMyVote.load(new RakireLoaderConfig.VoteKey(moi, duel.getId()))
                .thenCompose(pourQui -> pourQui == null
                        ? CompletableFuture.completedFuture(null)
                        : usersById.load(pourQui));
    }
}
