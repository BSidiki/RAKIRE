package com.rakire.support;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import javax.crypto.spec.SecretKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

/**
 * Fabrique un jeton parfaitement formé — bon émetteur, revendications complètes, non
 * expiré — mais signé avec une clé que le serveur ne connaît pas.
 *
 * <p>C'est le cas qui compte pour un test de sécurité : un jeton syntaxiquement cassé
 * serait rejeté par n'importe quelle implémentation, y compris une qui ne vérifierait
 * jamais la signature.
 */
public final class UnknownKeyToken {

    private UnknownKeyToken() {
    }

    public static String create(String issuer) {
        byte[] autreCle = Base64.getDecoder().decode(TestSecrets.randomKey());
        JwtEncoder encoder = new NimbusJwtEncoder(
                new ImmutableSecret<>(new SecretKeySpec(autreCle, "HmacSHA256")));

        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject(UUID.randomUUID().toString())
                .issuedAt(now)
                .expiresAt(now.plusSeconds(900))
                .claim("roles", List.of("USER"))
                .claim("sid", UUID.randomUUID().toString())
                .build();

        return encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }
}
