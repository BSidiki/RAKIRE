package com.rakire.transcription;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;
import java.util.Objects;

/**
 * Réglages de la transcription automatique.
 *
 * @param enabled        permet de tout couper sans redéployer
 * @param maxDuration    durée transcrite au maximum par vidéo ; au-delà, on ne transcrit pas
 * @param monthlyMinutes plafond mensuel, toutes vidéos confondues
 * @param maxAttempts    tentatives avant abandon définitif
 * @param retryBackoff   recul de base entre deux tentatives, doublé à chaque échec
 * @param openai         fournisseur OpenAI ; d'autres viendront pour les langues nationales
 */
@ConfigurationProperties(prefix = "app.transcription")
public record TranscriptionProperties(
        boolean enabled,
        Duration maxDuration,
        int monthlyMinutes,
        int maxAttempts,
        Duration retryBackoff,
        OpenAi openai
) {

    public TranscriptionProperties {
        exiger(maxDuration, "app.transcription.max-duration");
        exiger(retryBackoff, "app.transcription.retry-backoff");
        exiger(openai, "app.transcription.openai");
        if (monthlyMinutes <= 0) {
            throw new IllegalStateException("app.transcription.monthly-minutes doit être positif");
        }
        if (maxAttempts <= 0) {
            throw new IllegalStateException("app.transcription.max-attempts doit être positif");
        }
    }

    public long monthlySeconds() {
        return (long) monthlyMinutes * 60;
    }

    /**
     * @param model     {@code whisper-1} est le seul modèle OpenAI à renvoyer du WebVTT
     *                  horodaté. Les modèles gpt-4o de transcription ne rendent que du
     *                  texte : utilisables pour {@code videos.transcript}, mais ils ne
     *                  produisent aucun sous-titre affichable
     * @param languages langues couvertes par ce fournisseur
     */
    public record OpenAi(String baseUrl, String apiKey, String model, List<String> languages,
                         Duration timeout) {

        /** Modèles connus pour renvoyer des sous-titres horodatés. */
        private static final List<String> HORODATENT = List.of("whisper-1");

        public OpenAi {
            exiger(baseUrl, "app.transcription.openai.base-url");
            exiger(model, "app.transcription.openai.model");
            exiger(languages, "app.transcription.openai.languages");
            exiger(timeout, "app.transcription.openai.timeout");
        }

        /** Une clé absente désactive le fournisseur, sans empêcher le démarrage. */
        public boolean configure() {
            return apiKey != null && !apiKey.isBlank();
        }

        public boolean horodate() {
            return HORODATENT.contains(model);
        }
    }

    private static void exiger(Object valeur, String propriete) {
        Objects.requireNonNull(valeur, () -> "Propriété manquante : " + propriete);
        if (valeur instanceof String texte && texte.isBlank()) {
            throw new IllegalStateException("Propriété vide : " + propriete);
        }
    }
}
