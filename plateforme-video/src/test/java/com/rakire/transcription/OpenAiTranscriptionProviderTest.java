package com.rakire.transcription;

import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * Vérifie l'appel à OpenAI sans appeler OpenAI.
 */
class OpenAiTranscriptionProviderTest {

    private static final String CLE = "sk-cle-de-test";

    @Test
    @DisplayName("whisper-1 est appelé en demandant du WebVTT, et le texte en est dérivé")
    void demandeDuVttAvecWhisper(@TempDir Path dossier) throws Exception {
        String vtt = "WEBVTT\n\n00:00:00.000 --> 00:00:02.000\nBonjour Ouaga.\n";
        Contexte ctx = contexte("whisper-1");

        ctx.serveur.expect(requestTo("https://api.openai.test/v1/audio/transcriptions"))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + CLE))
                .andRespond(withSuccess(vtt, MediaType.TEXT_PLAIN));

        var resultat = ctx.provider.transcribe(audio(dossier), "fr");

        assertThat(resultat.aDesSousTitres()).isTrue();
        assertThat(resultat.vtt()).isEqualTo(vtt);
        assertThat(resultat.text())
                .as("le texte est tiré du VTT, sans second appel facturé")
                .isEqualTo("Bonjour Ouaga.");
        ctx.serveur.verify();
    }

    @Test
    @DisplayName("Un modèle gpt-4o ne produit que du texte, jamais de sous-titres")
    void modeleSansHorodatage(@TempDir Path dossier) throws Exception {
        // C'est la limite qui a fait retenir whisper-1 : les modèles gpt-4o de
        // transcription ne savent pas horodater.
        Contexte ctx = contexte("gpt-4o-mini-transcribe");

        ctx.serveur.expect(requestTo("https://api.openai.test/v1/audio/transcriptions"))
                .andRespond(withSuccess("{\"text\":\"Bonjour Ouaga.\"}", MediaType.APPLICATION_JSON));

        var resultat = ctx.provider.transcribe(audio(dossier), "fr");

        assertThat(resultat.aDesSousTitres()).isFalse();
        assertThat(resultat.text()).isEqualTo("Bonjour Ouaga.");
    }

    @Test
    @DisplayName("Une panne du fournisseur devient une erreur métier, sans fuite de détail")
    void traduitUnePanne(@TempDir Path dossier) throws Exception {
        Contexte ctx = contexte("whisper-1");
        ctx.serveur.expect(requestTo(org.hamcrest.Matchers.containsString("/audio/transcriptions")))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).body("{\"error\":{\"code\":\"rate_limit\"}}"));

        assertThatThrownBy(() -> ctx.provider.transcribe(audio(dossier), "fr"))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> {
                    assertThat(((ApiException) e).getCode()).isEqualTo(ErrorCode.TRANSCRIPTION_FAILED);
                    assertThat(e.getMessage()).doesNotContain("rate_limit").doesNotContain(CLE);
                });
    }

    @Test
    @DisplayName("Seules les langues déclarées sont couvertes")
    void couvreLesLanguesDeclarees() {
        // Le mooré et le dioula n'ont pas de fournisseur : ces vidéos ne doivent pas être
        // inscrites plutôt qu'échouer en boucle.
        TranscriptionProvider provider = contexte("whisper-1").provider;

        assertThat(provider.supports("fr")).isTrue();
        assertThat(provider.supports("mos")).isFalse();
        assertThat(provider.supports("dyu")).isFalse();
        assertThat(provider.supports(null)).isFalse();
    }

    @Test
    @DisplayName("Sans clé, le fournisseur ne couvre aucune langue")
    void inactifSansCle() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer.bindTo(builder).build();
        TranscriptionProvider provider = new OpenAiTranscriptionProvider(
                proprietes("whisper-1", null), builder);

        assertThat(provider.supports("fr"))
                .as("une clé absente doit désactiver le fournisseur, pas faire échouer les vidéos")
                .isFalse();
    }

    // ------------------------------------------------------------------

    private record Contexte(OpenAiTranscriptionProvider provider, MockRestServiceServer serveur) {}

    private static Contexte contexte(String modele) {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer serveur = MockRestServiceServer.bindTo(builder).build();
        return new Contexte(new OpenAiTranscriptionProvider(proprietes(modele, CLE), builder), serveur);
    }

    private static TranscriptionProperties proprietes(String modele, String cle) {
        return new TranscriptionProperties(true, Duration.ofMinutes(3), 600, 4, Duration.ofMinutes(5),
                new TranscriptionProperties.OpenAi("https://api.openai.test/v1", cle, modele,
                        List.of("fr"), Duration.ofMinutes(2)));
    }

    private static Path audio(Path dossier) throws Exception {
        Path fichier = dossier.resolve("audio.mp3");
        Files.write(fichier, new byte[] {0x49, 0x44, 0x33, 0x04});
        return fichier;
    }
}
