package com.rakire.graphql;

import com.rakire.domain.common.City;
import com.rakire.domain.enums.DmPolicy;
import com.rakire.domain.enums.UserStatus;
import com.rakire.domain.user.User;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.CityRepository;
import com.rakire.repository.UserRepository;
import com.rakire.service.UserService;
import org.springframework.data.domain.PageRequest;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Controller;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Requêtes et mutations du module utilisateurs. */
@Controller
public class UserController {

    /** Plafond serveur de la pagination, quel que soit le {@code first} demandé. */
    private static final int MAX_PAGE = 50;

    public record UpdateProfileInput(String displayName, String bio, Integer cityId, String language,
                                     DmPolicy dmPolicy, Boolean dataSaver, String avatarKey) {}

    private final UserRepository users;
    private final CityRepository cities;
    private final UserService userService;

    public UserController(UserRepository users, CityRepository cities, UserService userService) {
        this.users = users;
        this.cities = cities;
        this.userService = userService;
    }

    // ---------------------------------------------------------------- requêtes

    /** Public. Un compte suspendu ou supprimé est traité comme inexistant. */
    @QueryMapping
    public User user(@Argument String username) {
        return users.findByUsername(username == null ? "" : username.trim().toLowerCase(Locale.ROOT))
                .filter(u -> u.getStatus() == UserStatus.ACTIVE)
                .orElse(null);
    }

    /** Public. */
    @QueryMapping
    public List<City> cities(@Argument String countryCode) {
        return cities.findByCountryCodeOrderByNameAsc(
                countryCode == null ? "" : countryCode.trim().toUpperCase(Locale.ROOT));
    }

    @QueryMapping
    @PreAuthorize("isAuthenticated()")
    public UserPage searchUsers(@Argument String query, @Argument Integer first, @Argument String after) {
        String terme = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (terme.length() < 2) {
            // En deçà, la recherche ramènerait une part énorme de la table pour rien.
            return UserPage.vide();
        }
        int taille = taille(first);

        Integer apresCompte = null;
        UUID apresId = null;
        if (after != null) {
            String[] parties = Cursors.decode(after, 2);
            apresCompte = Integer.valueOf(parties[0]);
            apresId = UUID.fromString(parties[1]);
        }

        List<User> trouves = users.searchActive(terme + "%", apresCompte, apresId, PageRequest.of(0, taille + 1));
        return page(trouves, taille, u -> Cursors.encode(u.getFollowerCount(), u.getId()));
    }

    @QueryMapping
    @PreAuthorize("isAuthenticated()")
    public UserPage followers(@Argument String userId, @Argument Integer first, @Argument String after) {
        UUID cible = uuid(userId);
        int taille = taille(first);
        Curseur curseur = Curseur.lire(after);

        PageRequest page = PageRequest.of(0, taille + 1);
        List<User> trouves = curseur.date() == null
                ? users.followersFirst(cible, page)
                : users.followersAfter(cible, curseur.date(), curseur.id(), page);
        // L'utilisateur affiché est l'abonné : il suit le profil consulté.
        return page(trouves, taille, u -> curseurAbonnement(u.getId(), cible, u.getId()));
    }

    @QueryMapping
    @PreAuthorize("isAuthenticated()")
    public UserPage following(@Argument String userId, @Argument Integer first, @Argument String after) {
        UUID cible = uuid(userId);
        int taille = taille(first);
        Curseur curseur = Curseur.lire(after);

        PageRequest page = PageRequest.of(0, taille + 1);
        List<User> trouves = curseur.date() == null
                ? users.followingFirst(cible, page)
                : users.followingAfter(cible, curseur.date(), curseur.id(), page);
        // L'utilisateur affiché est suivi par le profil consulté.
        return page(trouves, taille, u -> curseurAbonnement(cible, u.getId(), u.getId()));
    }

    // --------------------------------------------------------------- mutations

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public User follow(@Argument String userId, @AuthenticationPrincipal Jwt jwt) {
        return userService.follow(moi(jwt), uuid(userId));
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public User unfollow(@Argument String userId, @AuthenticationPrincipal Jwt jwt) {
        return userService.unfollow(moi(jwt), uuid(userId));
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public boolean blockUser(@Argument String userId, @AuthenticationPrincipal Jwt jwt) {
        return userService.block(moi(jwt), uuid(userId));
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public boolean unblockUser(@Argument String userId, @AuthenticationPrincipal Jwt jwt) {
        return userService.unblock(moi(jwt), uuid(userId));
    }

    /** Renvoie le type Me, porté par l'entité User (voir MeController). */
    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public User updateProfile(@Argument UpdateProfileInput input, @AuthenticationPrincipal Jwt jwt) {
        return userService.updateProfile(moi(jwt), input.displayName(), input.bio(), input.cityId(),
                input.language(), input.dmPolicy(), input.dataSaver(), input.avatarKey());
    }

    // ----------------------------------------------------------------- outils

    /** Position dans une liste triée par date d'abonnement. */
    private record Curseur(Instant date, UUID id) {
        static Curseur lire(String after) {
            if (after == null) {
                return new Curseur(null, null);
            }
            String[] parties = Cursors.decode(after, 2);
            return new Curseur(Instant.parse(parties[0]), UUID.fromString(parties[1]));
        }
    }

    /**
     * Curseur d'une ligne de liste d'abonnements : la date du lien, et l'identifiant de
     * l'utilisateur affiché — les deux colonnes exactes de l'ordre de tri.
     *
     * <p>Une requête par page, pour la dernière ligne seulement.
     */
    private String curseurAbonnement(UUID follower, UUID followee, UUID affiche) {
        return users.findFollowDate(follower, followee)
                .map(date -> Cursors.encode(date, affiche))
                .orElse(null);
    }

    /**
     * Une ligne de plus est demandée à la base pour savoir s'il reste une page, sans
     * exécuter de COUNT séparé.
     */
    private static UserPage page(List<User> trouves, int taille,
                                 java.util.function.Function<User, String> curseurDe) {
        boolean encore = trouves.size() > taille;
        List<User> items = encore ? trouves.subList(0, taille) : trouves;
        String suivant = items.isEmpty() ? null : curseurDe.apply(items.get(items.size() - 1));
        return new UserPage(List.copyOf(items), encore ? suivant : null, encore);
    }

    private static int taille(Integer first) {
        if (first == null) {
            return 20;
        }
        if (first <= 0) {
            throw new ApiException(ErrorCode.VALIDATION, "Le nombre d'éléments demandé doit être positif");
        }
        return Math.min(first, MAX_PAGE);
    }

    private static UUID moi(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }

    private static UUID uuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new ApiException(ErrorCode.VALIDATION, "Identifiant invalide");
        }
    }
}
