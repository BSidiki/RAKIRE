package com.rakire.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.util.Base64;

@Configuration
public class JwtConfig {

    @Bean
    SecretKey jwtSigningKey(AuthProperties props) {
        exigerResolu(props.jwtSecret(), "JWT_SECRET");
        exigerResolu(props.otpPepper(), "OTP_PEPPER");

        if (props.jwtSecret() == null || props.jwtSecret().isBlank()) {
            throw new IllegalStateException("JWT_SECRET manquant (openssl rand -base64 32)");
        }

        byte[] key;
        try {
            key = Base64.getDecoder().decode(props.jwtSecret().trim());
        } catch (IllegalArgumentException e) {
            // Sans ce rattrapage, le décodeur sort un « Illegal base64 character » qui ne
            // dit ni quelle propriété est en cause ni quoi faire.
            throw new IllegalStateException(
                    "JWT_SECRET n'est pas du Base64 valide (openssl rand -base64 32)", e);
        }
        if (key.length < 32) {
            throw new IllegalStateException("JWT_SECRET trop court : 32 octets minimum");
        }
        if (props.otpPepper() == null || props.otpPepper().length() < 32) {
            throw new IllegalStateException("OTP_PEPPER manquant ou trop court : 32 caractères "
                    + "minimum (openssl rand -base64 32)");
        }
        return new SecretKeySpec(key, "HmacSHA256");
    }

    /**
     * Détecte un place-holder non résolu, laissé tel quel par Spring.
     *
     * <p>Le cas courant : l'application est lancée <strong>sans le profil {@code dev}</strong>,
     * donc sans {@code application-dev.yml}, et sans variable d'environnement correspondante.
     * La valeur reste la chaîne {@code ${JWT_SECRET}}, que le décodeur Base64 refuse sur son
     * {@code $} — d'où un « Illegal base64 character 24 » parfaitement opaque, qui envoie
     * chercher un secret corrompu alors qu'il n'est simplement pas chargé.
     */
    private static void exigerResolu(String valeur, String nom) {
        if (valeur != null && valeur.startsWith("${")) {
            throw new IllegalStateException(nom + " n'est pas résolu : la configuration a été "
                    + "chargée sans sa valeur. Lancez avec le profil dev "
                    + "(mvn spring-boot:run -Dspring-boot.run.profiles=dev), ou définissez la "
                    + "variable d'environnement " + nom + ".");
        }
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey jwtSigningKey) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(jwtSigningKey));
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey jwtSigningKey, AuthProperties props) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(jwtSigningKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(props.issuer()));
        return decoder;
    }
}
