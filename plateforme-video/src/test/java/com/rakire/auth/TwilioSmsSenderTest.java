package com.rakire.auth;

import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.Base64;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * Vérifie la requête envoyée à Twilio sans jamais appeler Twilio.
 */
class TwilioSmsSenderTest {

    private static final String ACCOUNT_SID = "ACtest-sid-factice";
    private static final String AUTH_TOKEN = "jeton-de-test";
    private static final String FROM = "+15005550006";

    private MockRestServiceServer twilio;
    private TwilioSmsSender sender;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        twilio = MockRestServiceServer.bindTo(builder).build();
        sender = new TwilioSmsSender(builder, ACCOUNT_SID, AUTH_TOKEN, FROM);
    }

    @Test
    @DisplayName("Le message part vers le bon compte, avec le destinataire et le texte")
    void envoieLeMessageAuBonEndpoint() {
        String attendu = Base64.getEncoder().encodeToString(
                (ACCOUNT_SID + ":" + AUTH_TOKEN).getBytes(StandardCharsets.UTF_8));

        twilio.expect(requestTo("https://api.twilio.com/2010-04-01/Accounts/"
                        + ACCOUNT_SID + "/Messages.json"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Basic " + attendu))
                .andExpect(content().string(org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("To=%2B22670123456"),
                        org.hamcrest.Matchers.containsString("From=%2B15005550006"),
                        org.hamcrest.Matchers.containsString("Body="))))
                .andRespond(withSuccess("{\"sid\":\"SM123\",\"status\":\"queued\"}",
                        MediaType.APPLICATION_JSON));

        sender.send("+22670123456", "Votre code de vérification : 123456");

        twilio.verify();
    }

    @Test
    @DisplayName("Un refus de Twilio devient une erreur métier, sans détail technique")
    void traduitUnRefusEnErreurMetier() {
        twilio.expect(requestTo(org.hamcrest.Matchers.containsString("/Messages.json")))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST)
                        .body("{\"code\":21211,\"message\":\"Invalid 'To' Phone Number\"}")
                        .contentType(MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> sender.send("+22670123456", "Votre code : 123456"))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> {
                    ApiException api = (ApiException) e;
                    assertThat(api.getCode()).isEqualTo(ErrorCode.SMS_SEND_FAILED);
                    assertThat(api.getMessage())
                            .as("aucun détail du fournisseur ne doit fuir vers le client")
                            .doesNotContain("21211")
                            .doesNotContain("Twilio");
                });
    }

    @Test
    @DisplayName("Une panne du fournisseur devient la même erreur métier")
    void traduitUnePanneEnErreurMetier() {
        twilio.expect(requestTo(org.hamcrest.Matchers.containsString("/Messages.json")))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThatThrownBy(() -> sender.send("+22670123456", "Votre code : 123456"))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.SMS_SEND_FAILED);
    }
}
