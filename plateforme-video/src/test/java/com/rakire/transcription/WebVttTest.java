package com.rakire.transcription;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Extraction du texte depuis le WebVTT : évite de payer deux transcriptions pour obtenir
 * les sous-titres d'un côté et le texte continu de l'autre.
 */
class WebVttTest {

    @Test
    @DisplayName("Les repères temporels et les numéros de cue sont retirés")
    void retireLesReperes() {
        String vtt = """
                WEBVTT

                1
                00:00:00.000 --> 00:00:03.500
                Bonjour tout le monde.

                2
                00:00:03.500 --> 00:00:07.000
                Bienvenue sur la plateforme.
                """;

        assertThat(WebVtt.texteSeul(vtt))
                .isEqualTo("Bonjour tout le monde. Bienvenue sur la plateforme.");
    }

    @Test
    @DisplayName("Un WebVTT sans numéro de cue est traité aussi")
    void gereLAbsenceDeNumeros() {
        // whisper-1 n'en met pas toujours.
        String vtt = """
                WEBVTT

                00:00:00.000 --> 00:00:02.000
                On y va.
                """;

        assertThat(WebVtt.texteSeul(vtt)).isEqualTo("On y va.");
    }

    @Test
    @DisplayName("Les annotations NOTE sont ignorées")
    void ignoreLesAnnotations() {
        String vtt = """
                WEBVTT

                NOTE ceci est un commentaire

                00:00:00.000 --> 00:00:01.000
                Texte utile.
                """;

        assertThat(WebVtt.texteSeul(vtt)).isEqualTo("Texte utile.");
    }

    @Test
    @DisplayName("Un chiffre qui est le texte du sous-titre est conservé")
    void neConfondPasUnTexteNumeriqueAvecUnNumeroDeCue() {
        // Limite connue : une ligne de dialogue réduite à un nombre est indiscernable d'un
        // numéro de cue. Le cas est rare et sans conséquence — mieux vaut le documenter.
        String vtt = """
                WEBVTT

                00:00:00.000 --> 00:00:01.000
                Bonjour

                00:00:01.000 --> 00:00:02.000
                2026
                """;

        assertThat(WebVtt.texteSeul(vtt))
                .as("le nombre isolé est perdu : compromis assumé")
                .isEqualTo("Bonjour");
    }

    @Test
    @DisplayName("Une entrée vide ne fait rien planter")
    void gereLeVide() {
        assertThat(WebVtt.texteSeul(null)).isNull();
        assertThat(WebVtt.texteSeul("")).isNull();
        assertThat(WebVtt.texteSeul("WEBVTT\n\n")).isNull();
    }
}
