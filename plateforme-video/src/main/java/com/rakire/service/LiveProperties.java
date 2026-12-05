package com.rakire.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Réglages des directs et du serveur de diffusion (MediaMTX, R33).
 *
 * @param ingestUrl       racine de l'adresse RTMP de poussée ; chaque direct y ajoute son
 *                        identifiant, et l'hôte publie vers {@code {adresse}?key={clé}}
 * @param playbackBaseUrl racine HTTP de lecture HLS du serveur de diffusion
 * @param hookSecret      secret partagé avec le serveur de diffusion pour ses appels
 *                        (autorisation de publier, début et fin du signal). Vide : ces
 *                        appels sont tous refusés — rien ne se diffuse, rien ne s'ouvre.
 *                        <strong>Jamais écrit en dur</strong> (règle 4.4)
 * @param signalGrace     durée pendant laquelle un signal perdu peut revenir avant que le
 *                        direct soit terminé
 * @param abandonAfter    un direct ouvert sans qu'aucune image n'arrive est clos après ce
 *                        délai : l'hôte a renoncé, ou son téléphone n'a jamais pu envoyer
 */
@ConfigurationProperties(prefix = "app.live")
public record LiveProperties(String ingestUrl, String playbackBaseUrl, String hookSecret,
                             Duration signalGrace, Duration abandonAfter) {

    public LiveProperties {
        if (ingestUrl == null || ingestUrl.isBlank()) {
            throw new IllegalStateException("app.live.ingest-url est obligatoire");
        }
        ingestUrl = sansBarreFinale(ingestUrl);
        playbackBaseUrl = playbackBaseUrl == null || playbackBaseUrl.isBlank()
                ? null : sansBarreFinale(playbackBaseUrl);
        hookSecret = hookSecret == null ? "" : hookSecret;
        signalGrace = signalGrace == null ? Duration.ofSeconds(60) : signalGrace;
        abandonAfter = abandonAfter == null ? Duration.ofMinutes(5) : abandonAfter;
    }

    private static String sansBarreFinale(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
