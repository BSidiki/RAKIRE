package com.rakire.push;

import com.fasterxml.jackson.databind.JsonNode;
import com.google.auth.oauth2.GoogleCredentials;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Envoi par Firebase Cloud Messaging, API HTTP v1.
 *
 * <p>Activé par le profil {@code fcm}. Seule l'obtention du jeton d'accès passe par la
 * bibliothèque Google ; l'appel lui-même est un POST ordinaire, comme pour Twilio et
 * OpenAI. Le SDK Firebase complet apporterait gRPC et la moitié de Google Cloud pour un
 * seul appel HTTP.
 *
 * <p><strong>Un message par appareil.</strong> L'API v1 n'accepte qu'un jeton à la fois ;
 * l'ancien envoi groupé a été retiré. Le volume reste modeste — un utilisateur a rarement
 * plus de deux ou trois appareils.
 *
 * <p>Aucune exception ne sort d'ici : un push est un agrément, pas une opération dont
 * dépend le reste. Les échecs sont journalisés, et seuls les refus <strong>définitifs</strong>
 * remontent pour que le jeton soit oublié.
 */
@Component
@Profile("fcm")
public class FcmPushSender implements PushSender {

    private static final Logger log = LoggerFactory.getLogger(FcmPushSender.class);

    private static final String PORTEE = "https://www.googleapis.com/auth/firebase.messaging";

    /**
     * Refus définitifs : l'application a été désinstallée, ou le jeton a été révoqué.
     * Tout le reste — indisponibilité, quota, réseau — est passager et ne doit surtout pas
     * faire oublier un appareil valide.
     */
    private static final List<String> REFUS_DEFINITIFS = List.of(
            "UNREGISTERED", "INVALID_ARGUMENT", "SENDER_ID_MISMATCH");

    private final RestClient client;
    private final GoogleCredentials credentials;
    private final PushProperties properties;

    public FcmPushSender(RestClient.Builder builder, PushProperties properties) throws IOException {
        this.properties = properties;
        exiger(properties.projectId(), "app.push.project-id");
        exiger(properties.credentialsPath(), "app.push.credentials-path");

        try (FileInputStream fichier = new FileInputStream(properties.credentialsPath())) {
            this.credentials = GoogleCredentials.fromStream(fichier).createScoped(PORTEE);
        }
        this.client = builder.baseUrl("https://fcm.googleapis.com").build();
    }

    @Override
    public List<String> send(List<String> jetons, PushMessage message) {
        String acces;
        try {
            credentials.refreshIfExpired();
            acces = credentials.getAccessToken().getTokenValue();
        } catch (IOException | RuntimeException e) {
            log.warn("Jeton d'accès FCM indisponible, aucun push envoyé : {}", e.toString());
            return List.of();
        }

        List<String> aOublier = new ArrayList<>();
        for (String jeton : jetons) {
            if (refusDefinitif(jeton, message, acces)) {
                aOublier.add(jeton);
            }
        }
        return aOublier;
    }

    /** @return vrai si FCM refuse ce jeton de façon définitive */
    private boolean refusDefinitif(String jeton, PushMessage message, String acces) {
        try {
            client.post()
                    .uri("/v1/projects/{projet}/messages:send", properties.projectId())
                    .header("Authorization", "Bearer " + acces)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(corps(jeton, message))
                    .retrieve()
                    .toBodilessEntity();
            return false;
        } catch (org.springframework.web.client.RestClientResponseException e) {
            String code = codeDErreur(e);
            if (REFUS_DEFINITIFS.contains(code)) {
                log.info("Jeton d'appareil refusé définitivement ({}), il sera oublié", code);
                return true;
            }
            log.warn("Push non envoyé ({}) : {}", e.getStatusCode(), code);
            return false;
        } catch (RuntimeException e) {
            // Réseau, délai dépassé : passager par nature.
            log.warn("Push non envoyé : {}", e.toString());
            return false;
        }
    }

    private static Map<String, Object> corps(String jeton, PushMessage message) {
        return Map.of("message", Map.of(
                "token", jeton,
                "notification", Map.of("title", message.titre(), "body", message.corps()),
                "data", message.donnees()));
    }

    /**
     * Le motif précis se trouve dans {@code error.details[].errorCode}, pas dans le code
     * HTTP : un 404 et un 400 peuvent tous deux signifier « jeton mort » ou « requête
     * malformée », et les confondre reviendrait à oublier des appareils valides.
     */
    private static String codeDErreur(org.springframework.web.client.RestClientResponseException e) {
        try {
            JsonNode erreur = new com.fasterxml.jackson.databind.ObjectMapper()
                    .readTree(e.getResponseBodyAsString()).path("error");
            for (JsonNode detail : erreur.path("details")) {
                String code = detail.path("errorCode").asText(null);
                if (code != null) {
                    return code;
                }
            }
            return erreur.path("status").asText("INCONNU");
        } catch (Exception lecture) {
            return "INCONNU";
        }
    }

    private static void exiger(String valeur, String propriete) {
        if (valeur == null || valeur.isBlank()) {
            throw new IllegalStateException(propriete + " est obligatoire avec le profil fcm");
        }
    }
}
