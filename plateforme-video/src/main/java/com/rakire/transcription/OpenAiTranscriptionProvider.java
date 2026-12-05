package com.rakire.transcription;

import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;

/**
 * Transcription par l'API OpenAI.
 *
 * <p>Le modèle est configurable, mais tous ne se valent pas : <strong>seul
 * {@code whisper-1} renvoie du WebVTT horodaté</strong>. Les modèles gpt-4o de
 * transcription ne rendent que du texte ; utiles pour {@code videos.transcript}, ils ne
 * produisent aucun sous-titre affichable. La classe s'adapte au modèle configuré plutôt
 * que de supposer l'un ou l'autre.
 *
 * <p>Appel effectué depuis le backend, jamais depuis l'app mobile (règle 4.6). La clé
 * n'apparaît que dans l'en-tête d'autorisation et n'est jamais journalisée.
 */
@Component
public class OpenAiTranscriptionProvider implements TranscriptionProvider {

    private static final Logger log = LoggerFactory.getLogger(OpenAiTranscriptionProvider.class);

    private final TranscriptionProperties.OpenAi config;
    private final RestClient restClient;

    public OpenAiTranscriptionProvider(TranscriptionProperties properties, RestClient.Builder builder) {
        this.config = properties.openai();
        this.restClient = builder
                .baseUrl(config.baseUrl())
                .defaultHeader("Authorization", "Bearer " + (config.apiKey() == null ? "" : config.apiKey()))
                .build();

        if (!config.configure()) {
            log.info("Transcription OpenAI inactive : aucune clé configurée");
        } else if (!config.horodate()) {
            log.warn("Modèle {} : transcription sans horodatage, aucun sous-titre ne sera produit",
                    config.model());
        }
    }

    @Override
    public String name() {
        return "openai:" + config.model();
    }

    @Override
    public boolean supports(String language) {
        return config.configure() && language != null
                && config.languages().contains(language.trim().toLowerCase(Locale.ROOT));
    }

    @Override
    public Transcription transcribe(Path audio, String language) {
        MultiValueMap<String, Object> formulaire = new LinkedMultiValueMap<>();
        formulaire.add("file", new FileSystemResource(audio));
        formulaire.add("model", config.model());
        formulaire.add("language", language);
        // vtt quand le modèle sait horodater, json sinon : demander un format non supporté
        // ferait échouer l'appel plutôt que de se dégrader.
        formulaire.add("response_format", config.horodate() ? "vtt" : "json");

        try {
            if (config.horodate()) {
                String vtt = restClient.post()
                        .uri("/audio/transcriptions")
                        .contentType(MediaType.MULTIPART_FORM_DATA)
                        .body(formulaire)
                        .retrieve()
                        .body(String.class);
                return new Transcription(vtt, WebVtt.texteSeul(vtt));
            }

            Map<?, ?> reponse = restClient.post()
                    .uri("/audio/transcriptions")
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(formulaire)
                    .retrieve()
                    .body(Map.class);
            String texte = reponse == null ? null : String.valueOf(reponse.get("text"));
            return new Transcription(null, texte);

        } catch (RestClientException e) {
            // Le message du fournisseur peut être verbeux mais ne contient pas la clé :
            // celle-ci ne voyage que dans l'en-tête Authorization.
            log.error("Transcription OpenAI en échec ({}) : {}", config.model(), e.getMessage());
            throw new ApiException(ErrorCode.TRANSCRIPTION_FAILED, "La transcription a échoué");
        }
    }
}
