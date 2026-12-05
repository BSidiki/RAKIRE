package com.rakire.service;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Jetons d'accès LiveKit, signés par le serveur Rakiré.
 *
 * <p>Le jeton porte les droits : c'est LiveKit qui les applique, pas l'application. Un
 * spectateur reçoit un jeton qui ne permet <strong>que</strong> de recevoir — même une
 * application modifiée ne pourrait pas publier sa caméra dans le salon.
 *
 * <p>Aucun camp n'y figure (R46) : ni dans les droits, ni dans les métadonnées.
 */
@Component
public class LiveKitTokens {

    /** Ce qu'un participant peut faire dans le salon. */
    public enum Role {
        /** Publie caméra et micro. */
        HOST(true, false),
        /** Publie aussi (il parle), et administre le salon. */
        MODERATOR(true, true),
        /** Reçoit seulement. */
        VIEWER(false, false);

        final boolean publie;
        final boolean administre;

        Role(boolean publie, boolean administre) {
            this.publie = publie;
            this.administre = administre;
        }
    }

    private final RakireRoomProperties properties;
    private final Clock clock;

    public LiveKitTokens(RakireRoomProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * @param identite  l'identifiant du compte : c'est par lui que le modérateur désigne
     *                  quelqu'un à couper ou à retirer
     * @param nom       le pseudo affiché
     */
    public String emettre(String salon, UUID identite, String nom, Role role) {
        Instant maintenant = Instant.now(clock);
        Map<String, Object> droits = new LinkedHashMap<>();
        droits.put("room", salon);
        droits.put("roomJoin", true);
        droits.put("canSubscribe", true);
        droits.put("canPublish", role.publie);
        // Le chat et les réactions passent par le serveur Rakiré, qui les modère et permet
        // de les signaler : rien ne circule en direct entre participants.
        droits.put("canPublishData", false);
        if (role.publie) {
            droits.put("canPublishSources", List.of("camera", "microphone"));
        }
        if (role.administre) {
            droits.put("roomAdmin", true);
        }

        JWTClaimsSet revendications = new JWTClaimsSet.Builder()
                .issuer(properties.livekitApiKey())
                .subject(identite.toString())
                .jwtID(UUID.randomUUID().toString())
                .notBeforeTime(Date.from(maintenant))
                .expirationTime(Date.from(maintenant.plus(properties.joinTokenTtl())))
                .claim("name", nom)
                .claim("metadata", "{\"role\":\"" + role.name() + "\"}")
                .claim("video", droits)
                .build();
        try {
            SignedJWT jeton = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), revendications);
            jeton.sign(new MACSigner(properties.livekitApiSecret().getBytes(StandardCharsets.UTF_8)));
            return jeton.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException("Jeton LiveKit non signé", e);
        }
    }
}
