package com.rakire.graphql;

import com.rakire.domain.common.City;
import com.rakire.domain.user.User;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.media.MediaUrls;
import com.rakire.service.ProfileVideoService;
import com.rakire.service.MessagingPolicy;
import com.rakire.service.UserRelations;
import org.dataloader.DataLoader;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Controller;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Champs calculés du type public User.
 *
 * <p>Tous ceux qui dépendent du visiteur passent par un {@code DataLoader} : ils sont
 * résolus une fois par page, pas une fois par utilisateur affiché. Sans cela, dix profils
 * déclencheraient trente requêtes supplémentaires (R6).
 *
 * <p>{@code isFollowedByMe}, {@code followsMe} et {@code canMessage} partagent le même
 * chargeur : les trois se déduisent des mêmes relations, il serait absurde de les
 * interroger séparément.
 */
@Controller
public class UserFieldsController {

    /** Plafond de pagination, identique au reste de l'API. */
    private static final int MAX_PAGE = 50;

    private final MediaUrls mediaUrls;
    private final MessagingPolicy messagingPolicy;
    private final ProfileVideoService profileVideos;

    public UserFieldsController(MediaUrls mediaUrls, MessagingPolicy messagingPolicy,
                                ProfileVideoService profileVideos) {
        this.mediaUrls = mediaUrls;
        this.messagingPolicy = messagingPolicy;
        this.profileVideos = profileVideos;
    }

    /**
     * Vidéos publiées par ce profil.
     *
     * <p>Public : un visiteur non connecté voit les vidéos publiques. Ce que chacun a le
     * droit de voir est décidé par {@link ProfileVideoService}, qui seul connaît la
     * relation entre le visiteur et l'auteur.
     *
     * <p>Pas de {@code DataLoader} ici, contrairement aux autres champs dépendant du
     * visiteur : une liste paginée ne se regroupe pas comme un booléen. En pratique ce
     * champ n'est demandé que sur un profil à la fois, jamais sur une page de résultats.
     */
    @SchemaMapping(typeName = "User", field = "videos")
    public VideoPage videos(User user, @Argument Integer first, @Argument String after,
                            @AuthenticationPrincipal Jwt jwt) {
        Curseur curseur = Curseur.lire(after);
        ProfileVideoService.Page page = profileVideos.duProfil(
                user.getId(), viewerId(jwt), curseur.date(), curseur.id(), taille(first));
        return new VideoPage(page.items(), page.nextCursor(), page.hasMore());
    }

    private record Curseur(Instant date, UUID id) {
        static Curseur lire(String after) {
            if (after == null) {
                return new Curseur(null, null);
            }
            String[] parties = Cursors.decode(after, 2);
            return new Curseur(Instant.parse(parties[0]), UUID.fromString(parties[1]));
        }
    }

    private static int taille(Integer first) {
        if (first == null) {
            return 20;
        }
        if (first <= 0) {
            throw new ApiException(ErrorCode.VALIDATION,
                    "Le nombre d'éléments demandé doit être positif");
        }
        return Math.min(first, MAX_PAGE);
    }

    @SchemaMapping(typeName = "User", field = "avatarUrl")
    public String avatarUrl(User user) {
        return mediaUrls.url(user.getAvatarKey());
    }

    /**
     * open-in-view étant désactivé, le proxy lazy n'est plus utilisable ici : la ville est
     * rechargée, mais par lots. {@code getId()} sur un proxy Hibernate ne déclenche pas de
     * chargement, ce qui permet de récupérer la clé sans requête.
     */
    @SchemaMapping(typeName = "User", field = "city")
    public CompletableFuture<City> city(User user, DataLoader<Integer, City> userCities) {
        if (user.getCity() == null) {
            return CompletableFuture.completedFuture(null);
        }
        return userCities.load(user.getCity().getId());
    }

    @SchemaMapping(typeName = "User", field = "isFollowedByMe")
    public CompletableFuture<Boolean> isFollowedByMe(
            User user, @AuthenticationPrincipal Jwt jwt,
            DataLoader<UserRelations.Key, UserRelations> userRelations) {
        return relations(user, jwt, userRelations).thenApply(UserRelations::followedByMe);
    }

    @SchemaMapping(typeName = "User", field = "followsMe")
    public CompletableFuture<Boolean> followsMe(
            User user, @AuthenticationPrincipal Jwt jwt,
            DataLoader<UserRelations.Key, UserRelations> userRelations) {
        return relations(user, jwt, userRelations).thenApply(UserRelations::followsMe);
    }

    /**
     * Faux pour un visiteur anonyme, en cas de blocage, ou si la politique de messages du
     * destinataire ne le permet pas. Voir {@link MessagingPolicy} pour la règle complète,
     * protection des mineurs comprise.
     */
    @SchemaMapping(typeName = "User", field = "canMessage")
    public CompletableFuture<Boolean> canMessage(
            User user, @AuthenticationPrincipal Jwt jwt,
            DataLoader<UserRelations.Key, UserRelations> userRelations,
            DataLoader<UUID, User> usersById) {

        UUID moi = viewerId(jwt);
        if (moi == null) {
            return CompletableFuture.completedFuture(false);
        }
        // Le visiteur passe lui aussi par un chargeur : la clé étant la même pour tous les
        // profils de la page, son cache ramène le tout à une seule requête. Un findById
        // direct en ferait une par profil affiché, hors transaction.
        return relations(user, jwt, userRelations)
                .thenCombine(usersById.load(moi),
                        (relations, visiteur) -> messagingPolicy.canMessage(visiteur, user, relations));
    }

    private CompletableFuture<UserRelations> relations(
            User user, Jwt jwt, DataLoader<UserRelations.Key, UserRelations> loader) {

        UUID moi = viewerId(jwt);
        if (moi == null) {
            return CompletableFuture.completedFuture(UserRelations.AUCUNE);
        }
        return loader.load(new UserRelations.Key(moi, user.getId()));
    }

    private static UUID viewerId(Jwt jwt) {
        return jwt == null ? null : UUID.fromString(jwt.getSubject());
    }
}
