package com.rakire.auth;

import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.Map;

/**
 * Envoi de SMS via Twilio, activé par le profil {@code twilio}.
 *
 * <p>Sert à tester sur un vrai téléphone avant de disposer d'un contrat avec un opérateur
 * local. Le jour où celui-ci sera retenu, il suffira d'écrire une classe équivalente dans
 * ce paquet : aucun autre fichier n'a connaissance du fournisseur.
 *
 * <p>Appel direct de l'API REST plutôt que du SDK Twilio : une quarantaine de lignes, pas
 * de dépendance supplémentaire, et surtout la même forme que ce qu'exigera la passerelle
 * de l'opérateur local, qui n'aura pas de SDK Java.
 *
 * <p>Les délais de connexion et de lecture viennent de {@code spring.http.client.*}. Ils
 * comptent : cet appel a lieu pendant une transaction ouverte (voir R15 dans
 * docs/RISQUES.md), donc un fournisseur qui ne répond pas doit échouer vite plutôt que
 * retenir une connexion à la base.
 *
 * <p><strong>Le contenu du message n'est jamais journalisé</strong> : il porte le code OTP,
 * que la règle 4.4 du CLAUDE.md interdit d'écrire dans les journaux hors profil {@code dev}.
 * Le numéro est masqué, le jeton d'authentification n'apparaît nulle part.
 */
@Component
@Profile("twilio")
public class TwilioSmsSender implements SmsSender {

    private static final Logger log = LoggerFactory.getLogger(TwilioSmsSender.class);

    private final RestClient restClient;
    private final String from;

    public TwilioSmsSender(RestClient.Builder builder,
                           @Value("${app.sms.twilio.account-sid}") String accountSid,
                           @Value("${app.sms.twilio.auth-token}") String authToken,
                           @Value("${app.sms.twilio.from}") String from) {
        this.from = from;
        // Les délais viennent de spring.http.client.* : les poser ici écraserait la
        // fabrique de requêtes, et rendrait la classe intestable sans appeler Twilio.
        this.restClient = builder
                .baseUrl("https://api.twilio.com/2010-04-01/Accounts/" + accountSid)
                .defaultHeaders(headers -> headers.setBasicAuth(accountSid, authToken))
                .build();

        log.info("Envoi de SMS par Twilio, numéro émetteur {}", PhoneNumbers.mask(from));
    }

    @Override
    public void send(String phoneE164, String message) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("To", phoneE164);
        form.add("From", from);
        form.add("Body", message);

        try {
            Map<?, ?> reponse = restClient.post()
                    .uri("/Messages.json")
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(Map.class);

            // Le "sid" identifie le message chez Twilio : c'est la seule donnée utile
            // pour retrouver un envoi lors d'un incident.
            Object sid = reponse == null ? null : reponse.get("sid");
            log.info("SMS accepté par Twilio pour {} (sid={})", PhoneNumbers.mask(phoneE164), sid);

        } catch (RestClientException e) {
            // e.getMessage() peut contenir la réponse de Twilio, mais jamais nos identifiants :
            // ils ne voyagent que dans l'en-tête Authorization, absent du message d'erreur.
            log.error("Échec de l'envoi Twilio pour {} : {}", PhoneNumbers.mask(phoneE164), e.getMessage());
            throw new ApiException(ErrorCode.SMS_SEND_FAILED,
                    "Impossible d'envoyer le code pour l'instant, réessayez dans un moment");
        }
    }
}
