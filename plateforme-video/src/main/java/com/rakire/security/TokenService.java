package com.rakire.security;

import com.rakire.domain.auth.RefreshToken;
import com.rakire.domain.enums.UserStatus;
import com.rakire.domain.user.User;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.RefreshTokenRepository;
import com.rakire.repository.UserRepository;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Jeton d'accès : JWT court (15 min), vérifié sans base de données.
 * Jeton de rafraîchissement : opaque, long (30 j), stocké haché, remplacé à chaque usage.
 */
@Service
public class TokenService {

    public record IssuedTokens(String accessToken, String refreshToken, Instant accessExpiresAt) {}

    public record RefreshResult(IssuedTokens tokens, User user) {}

    private record Issued(IssuedTokens tokens, UUID refreshTokenId) {}

    private final JwtEncoder jwtEncoder;
    private final RefreshTokenRepository refreshTokens;
    private final UserRepository users;
    private final AuthProperties props;

    public TokenService(JwtEncoder jwtEncoder, RefreshTokenRepository refreshTokens,
                        UserRepository users, AuthProperties props) {
        this.jwtEncoder = jwtEncoder;
        this.refreshTokens = refreshTokens;
        this.users = users;
        this.props = props;
    }

    /** Ouvre une nouvelle session (à appeler dans une transaction). */
    public IssuedTokens issue(User user, UUID familyId, String userAgent) {
        return issueInternal(user, familyId, userAgent).tokens();
    }

    @Transactional(noRollbackFor = ApiException.class)
    public RefreshResult refresh(String rawToken, String userAgent) {
        Instant now = Instant.now();
        RefreshToken current = refreshTokens.findByTokenHash(Hashing.sha256Hex(rawToken == null ? "" : rawToken))
                .orElseThrow(TokenService::invalid);

        if (current.getRevokedAt() != null) {
            // Jeton déjà utilisé : probablement volé -> on coupe toute la session.
            // Limite connue : deux rafraîchissements simultanés depuis la même app déclenchent aussi
            // cette protection ; l'app doit sérialiser ses appels de rafraîchissement.
            refreshTokens.revokeFamily(current.getFamilyId(), now);
            throw invalid();
        }
        if (current.getExpiresAt().isBefore(now)) {
            throw invalid();
        }

        User user = users.findById(current.getUserId()).orElseThrow(TokenService::invalid);
        if (user.getStatus() != UserStatus.ACTIVE) {
            refreshTokens.revokeFamily(current.getFamilyId(), now);
            throw new ApiException(ErrorCode.ACCOUNT_DISABLED, "Ce compte n'est pas actif");
        }

        Issued next = issueInternal(user, current.getFamilyId(), userAgent);
        current.setRevokedAt(now);
        current.setReplacedBy(next.refreshTokenId());
        return new RefreshResult(next.tokens(), user);
    }

    /** Déconnecte la session (l'appareil) identifiée par le claim "sid". */
    @Transactional
    public void logout(UUID familyId) {
        refreshTokens.revokeFamily(familyId, Instant.now());
    }

    private Issued issueInternal(User user, UUID familyId, String userAgent) {
        Instant now = Instant.now();
        Instant accessExpiresAt = now.plus(props.accessTokenTtl());

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(props.issuer())
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(accessExpiresAt)
                .claim("roles", List.of(user.getRole().name()))
                .claim("sid", familyId.toString())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String accessToken = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();

        String rawRefresh = Hashing.randomToken(32);
        RefreshToken stored = refreshTokens.save(new RefreshToken(
                user.getId(), familyId, Hashing.sha256Hex(rawRefresh),
                now.plus(props.refreshTokenTtl()), userAgent));

        return new Issued(new IssuedTokens(accessToken, rawRefresh, accessExpiresAt), stored.getId());
    }

    private static ApiException invalid() {
        return new ApiException(ErrorCode.INVALID_REFRESH_TOKEN, "Session expirée, reconnectez-vous");
    }
}
