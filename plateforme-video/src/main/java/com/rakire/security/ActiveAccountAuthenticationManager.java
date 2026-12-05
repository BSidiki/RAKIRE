package com.rakire.security;

import com.rakire.domain.enums.UserStatus;
import com.rakire.domain.user.User;
import com.rakire.repository.UserRepository;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.UUID;

/**
 * Valide le JWT, puis relit le statut du compte en base avant d'accepter l'authentification.
 *
 * <p>Un abonnement WebSocket vit plusieurs heures, bien au-delà des 15 minutes du jeton
 * d'accès : sans cette vérification, un compte suspendu ou banni resterait abonné aux
 * notifications et aux lives jusqu'à ce qu'il ferme lui-même la connexion. La règle 4.4
 * du CLAUDE.md impose de revérifier le statut pour les opérations sensibles ; l'ouverture
 * d'une connexion durable en fait partie.
 *
 * <p>Le coût est d'une requête par connexion, pas par message.
 */
public class ActiveAccountAuthenticationManager implements AuthenticationManager {

    private final AuthenticationManager delegate;
    private final UserRepository users;

    public ActiveAccountAuthenticationManager(AuthenticationManager delegate, UserRepository users) {
        this.delegate = delegate;
        this.users = users;
    }

    @Override
    public Authentication authenticate(Authentication authentication) throws AuthenticationException {
        Authentication authenticated = delegate.authenticate(authentication);

        User user = users.findById(subjectOf(authenticated))
                .orElseThrow(() -> new BadCredentialsException("Compte introuvable"));
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new DisabledException("Ce compte n'est pas actif");
        }
        return authenticated;
    }

    /** Le sujet du jeton est l'identifiant de l'utilisateur (voir TokenService). */
    private static UUID subjectOf(Authentication authentication) {
        if (!(authentication instanceof JwtAuthenticationToken token)) {
            throw new BadCredentialsException("Jeton inattendu");
        }
        try {
            return UUID.fromString(token.getToken().getSubject());
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new BadCredentialsException("Sujet du jeton invalide");
        }
    }
}
