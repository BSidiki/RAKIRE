package com.rakire.moderation;

import com.fasterxml.jackson.databind.JsonNode;
import com.rakire.domain.enums.ModerationDecision;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Map;
import java.util.Optional;

/**
 * Pré-tri de la file par l'API de modération d'OpenAI.
 *
 * <p>Appelé <strong>depuis le serveur</strong>, jamais depuis l'application mobile
 * (règle 4.6) : une clé d'API embarquée dans un client Android est une clé publique.
 *
 * <p>Réutilise la clé de la transcription. Sans elle, ce composant n'est pas créé et
 * {@link NoContentModerator} prend sa place : la modération humaine fonctionne seule, la
 * file n'est simplement pas pré-triée.
 *
 * <p><strong>Son avis n'est jamais suivi d'effet.</strong> Il renseigne le modérateur, qui
 * décide. La distinction compte ici plus qu'ailleurs : ce classificateur n'a aucune
 * connaissance de la rakiré et signalerait comme du harcèlement une taquinerie parfaitement
 * consentie entre alliés.
 */
@Component
@ConditionalOnProperty(prefix = "app.transcription.openai", name = "api-key")
public class OpenAiContentModerator implements ContentModerator {

    private static final Logger log = LoggerFactory.getLogger(OpenAiContentModerator.class);

    /** Au-delà, on tronque : le début d'un texte suffit à repérer ce qui pose problème. */
    private static final int TEXTE_MAX = 4000;

    /**
     * Catégories traitées comme graves, à faire remonter en tête de file.
     *
     * <p>Les autres sont signalées sans être priorisées : le seuil de ce classificateur ne
     * connaît ni le contexte local ni la rakiré.
     */
    private static final java.util.Set<String> GRAVES = java.util.Set.of(
            "sexual/minors", "violence/graphic", "self-harm", "self-harm/intent",
            "self-harm/instructions");

    private final RestClient client;
    private final String modele;

    public OpenAiContentModerator(RestClient.Builder builder,
                                  com.rakire.transcription.TranscriptionProperties properties) {
        this.client = builder
                .baseUrl(properties.openai().baseUrl())
                .defaultHeader("Authorization", "Bearer " + properties.openai().apiKey())
                .build();
        this.modele = "omni-moderation-latest";
    }

    @Override
    public Optional<Avis> analyser(String texte) {
        String contenu = texte == null ? "" : texte.trim();
        if (contenu.isEmpty()) {
            return Optional.empty();
        }
        if (contenu.length() > TEXTE_MAX) {
            contenu = contenu.substring(0, TEXTE_MAX);
        }

        try {
            JsonNode reponse = client.post()
                    .uri("/moderations")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("model", modele, "input", contenu))
                    .retrieve()
                    .body(JsonNode.class);

            return lire(reponse);
        } catch (RuntimeException e) {
            // Un pré-tri manquant dégrade le confort des modérateurs, rien de plus : la
            // file reste consultable et les signalements sont tous là.
            log.warn("Analyse automatique indisponible : {}", e.toString());
            return Optional.empty();
        }
    }

    private static Optional<Avis> lire(JsonNode reponse) {
        if (reponse == null) {
            return Optional.empty();
        }
        JsonNode resultat = reponse.path("results").path(0);
        if (resultat.isMissingNode()) {
            return Optional.empty();
        }

        String categorie = categorieSaillante(resultat.path("categories"));
        if (categorie == null) {
            return Optional.of(new Avis(ModerationDecision.ALLOW, null));
        }
        // BLOCK n'entraîne aucun blocage : c'est l'avis le plus fort que peut rendre un
        // analyseur, et il ne sert qu'à placer le signalement en tête de file.
        return Optional.of(new Avis(
                GRAVES.contains(categorie) ? ModerationDecision.BLOCK : ModerationDecision.REVIEW,
                categorie));
    }

    /** Première catégorie signalée par le fournisseur, s'il y en a une. */
    private static String categorieSaillante(JsonNode categories) {
        java.util.Iterator<Map.Entry<String, JsonNode>> champs = categories.fields();
        while (champs.hasNext()) {
            Map.Entry<String, JsonNode> champ = champs.next();
            if (champ.getValue().asBoolean(false)) {
                return champ.getKey();
            }
        }
        return null;
    }
}
