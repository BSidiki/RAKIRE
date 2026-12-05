package com.rakire.security;

import com.rakire.domain.enums.UserRole;
import com.rakire.domain.enums.UserStatus;
import com.rakire.domain.user.User;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.UserRepository;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.UUID;

/**
 * Point de contrôle d'accès unique des abonnements GraphQL.
 *
 * <p><strong>Toute méthode {@code @SubscriptionMapping} doit commencer par un appel à ce
 * composant</strong>, même celles qui sont publiques — {@link #publicAccess()} rend alors
 * l'intention explicite. Cette règle est vérifiée automatiquement par
 * {@code SubscriptionAuthorizationRuleTest} : un abonnement qui l'oublierait fait échouer
 * la construction.
 *
 * <p>Pourquoi ce composant plutôt que {@code @PreAuthorize} : sur le transport WebSocket,
 * {@code SecurityContextHolder} est alimenté par le contexte du handshake HTTP, où aucun
 * jeton ne circule. Il contient donc un jeton anonyme, et {@code @PreAuthorize} refuserait
 * tous les abonnements, y compris authentifiés. Voir R12 dans docs/RISQUES.md.
 * <strong>Les requêtes et mutations HTTP ne sont pas concernées</strong> et continuent
 * d'utiliser {@code @PreAuthorize}, conformément à la règle 4.4 du CLAUDE.md.
 *
 * <p>Le statut du compte est relu en base à chaque abonnement : la connexion WebSocket
 * peut avoir été ouverte plusieurs heures plus tôt, et un compte banni depuis ne doit pas
 * pouvoir ouvrir un nouvel abonnement sur cette connexion.
 */
@Component
public class SubscriptionAuthorizer {

    private final UserRepository users;

    public SubscriptionAuthorizer(UserRepository users) {
        this.users = users;
    }

    /**
     * Abonnement ouvert aux visiteurs anonymes (fil public, chat d'un live...).
     * Ne fait rien : sert à déclarer l'intention et à satisfaire la règle de contrôle.
     */
    public void publicAccess() {
        // Aucun contrôle : l'abonnement est public par décision explicite.
    }

    /**
     * Exige un utilisateur connecté et actif.
     *
     * <p>Le résultat est un {@link Mono} et non une valeur directe, pour une raison de
     * comportement, pas de style : une exception levée de façon synchrone par un data
     * fetcher d'abonnement empêche Spring GraphQL de créer le flux, et il ferme alors
     * <strong>toute la connexion WebSocket</strong> (code 1011). Le client perdrait ses
     * autres abonnements et n'aurait aucun code d'erreur exploitable. En échouant dans le
     * flux, le refus devient une erreur d'abonnement ordinaire, porteuse de son
     * {@code extensions.code}, et la connexion survit.
     *
     * <p>Usage : {@code return authorizer.requireUser(jwt).flatMapMany(publisher::forUser);}
     *
     * @param jwt le jeton résolu par {@code @AuthenticationPrincipal}, null si anonyme
     * @return l'identifiant de l'utilisateur
     */
    public Mono<UUID> requireUser(Jwt jwt) {
        return Mono.fromCallable(() -> activeUser(jwt).getId());
    }

    /**
     * Exige un utilisateur connecté, actif, et disposant au moins du rôle demandé.
     * La hiérarchie suit l'ordre de déclaration de {@link UserRole}
     * (USER &lt; CREATOR &lt; MODERATOR &lt; ADMIN), comme la RoleHierarchy de SecurityConfig.
     */
    public Mono<UUID> requireRole(Jwt jwt, UserRole minimumRole) {
        return Mono.fromCallable(() -> {
            User user = activeUser(jwt);
            if (user.getRole().ordinal() < minimumRole.ordinal()) {
                throw new ApiException(ErrorCode.FORBIDDEN, "Vous n'avez pas les droits nécessaires");
            }
            return user.getId();
        });
    }

    private User activeUser(Jwt jwt) {
        if (jwt == null) {
            throw new ApiException(ErrorCode.UNAUTHENTICATED, "Connectez-vous pour accéder à ce contenu");
        }
        UUID userId;
        try {
            userId = UUID.fromString(jwt.getSubject());
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new ApiException(ErrorCode.UNAUTHENTICATED, "Session invalide, reconnectez-vous");
        }

        User user = users.findById(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHENTICATED, "Session invalide, reconnectez-vous"));
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new ApiException(ErrorCode.ACCOUNT_DISABLED, "Ce compte n'est pas actif");
        }
        return user;
    }
}
