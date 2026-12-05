package com.rakire.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Réglages des salons rakiré et du serveur de conférence LiveKit.
 *
 * @param livekitUrl       adresse WebSocket de LiveKit, remise à l'application
 * @param livekitApiKey    identifiant de la clé d'API LiveKit
 * @param livekitApiSecret secret de cette clé : signe les jetons d'accès. <strong>Jamais écrit
 *                         en dur</strong> (règle 4.4). Vide : aucun jeton n'est émis, les
 *                         salons se proposent mais ne s'ouvrent pas
 * @param invitationTtl    délai de réponse de l'invité ; le silence ne vaut jamais accord
 * @param joinTokenTtl     validité d'un jeton pour ENTRER ; la session, elle, dure le salon
 * @param backstageBefore  les hôtes et le modérateur peuvent entrer en coulisses tant de temps
 *                         avant l'horaire, pour régler caméra et son avant d'ouvrir
 */
@ConfigurationProperties(prefix = "app.rakire-room")
public record RakireRoomProperties(String livekitUrl, String livekitApiKey, String livekitApiSecret,
                                   Duration invitationTtl, Duration joinTokenTtl,
                                   Duration backstageBefore) {

    public RakireRoomProperties {
        livekitUrl = livekitUrl == null ? "" : livekitUrl;
        livekitApiKey = livekitApiKey == null ? "" : livekitApiKey;
        livekitApiSecret = livekitApiSecret == null ? "" : livekitApiSecret;
        invitationTtl = invitationTtl == null ? Duration.ofHours(48) : invitationTtl;
        joinTokenTtl = joinTokenTtl == null ? Duration.ofMinutes(15) : joinTokenTtl;
        backstageBefore = backstageBefore == null ? Duration.ofMinutes(30) : backstageBefore;
    }

    /** LiveKit est-il configuré ? Un secret trop court ne signerait rien de sûr. */
    public boolean livekitConfigure() {
        return !livekitUrl.isBlank() && !livekitApiKey.isBlank() && livekitApiSecret.length() >= 32;
    }
}
