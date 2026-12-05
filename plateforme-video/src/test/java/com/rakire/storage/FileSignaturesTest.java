package com.rakire.storage;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Reconnaissance du format réel d'un fichier.
 *
 * <p>C'est ce qui sépare un envoi honnête d'un exécutable rebaptisé {@code image/jpeg}, et
 * la condition posée avant de recopier quoi que ce soit vers le bucket servi au public.
 */
class FileSignaturesTest {

    @Test
    @DisplayName("Reconnaît les images acceptées")
    void images() {
        assertThat(FileSignatures.detecter(octets(0xFF, 0xD8, 0xFF, 0xE0)))
                .isEqualTo("image/jpeg");
        assertThat(FileSignatures.detecter(
                octets(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)))
                .isEqualTo("image/png");
        assertThat(FileSignatures.detecter(webp())).isEqualTo("image/webp");
    }

    @Test
    @DisplayName("Distingue MP4 et QuickTime, qui partagent la même en-tête")
    void conteneursIsoBmff() {
        assertThat(FileSignatures.detecter(ftyp("isom"))).isEqualTo("video/mp4");
        assertThat(FileSignatures.detecter(ftyp("qt  "))).isEqualTo("video/quicktime");
        assertThat(FileSignatures.detecter(ftyp("M4A "))).isEqualTo("audio/mp4");
    }

    @Test
    @DisplayName("Un exécutable annoncé comme une image n'est pas reconnu")
    void executableRebaptise() {
        // Le point du test : c'est exactement ce qu'un client modifié enverrait en
        // déclarant image/jpeg. Rendre null le fait refuser ; deviner l'accepterait.
        byte[] pe = octets('M', 'Z', 0x90, 0x00, 0x03, 0x00, 0x00, 0x00);
        byte[] elf = octets(0x7F, 'E', 'L', 'F', 0x02, 0x01, 0x01, 0x00);

        assertThat(FileSignatures.detecter(pe)).isNull();
        assertThat(FileSignatures.detecter(elf)).isNull();
    }

    @Test
    @DisplayName("Un fichier trop court ou vide n'est pas reconnu")
    void tropCourt() {
        assertThat(FileSignatures.detecter(null)).isNull();
        assertThat(FileSignatures.detecter(new byte[0])).isNull();
        assertThat(FileSignatures.detecter(octets(0xFF, 0xD8))).isNull();
    }

    @Test
    @DisplayName("Un RIFF qui n'est pas du WebP n'est pas pris pour une image")
    void riffQuiNEstPasWebp() {
        // Un WAV commence aussi par RIFF : seuls les octets 8 à 11 les distinguent.
        byte[] wav = new byte[16];
        System.arraycopy("RIFF".getBytes(StandardCharsets.US_ASCII), 0, wav, 0, 4);
        System.arraycopy("WAVE".getBytes(StandardCharsets.US_ASCII), 0, wav, 8, 4);

        assertThat(FileSignatures.detecter(wav)).isNull();
    }

    // ------------------------------------------------------------------

    private static byte[] octets(int... valeurs) {
        byte[] resultat = new byte[valeurs.length];
        for (int i = 0; i < valeurs.length; i++) {
            resultat[i] = (byte) valeurs[i];
        }
        return resultat;
    }

    private static byte[] webp() {
        byte[] donnees = new byte[16];
        System.arraycopy("RIFF".getBytes(StandardCharsets.US_ASCII), 0, donnees, 0, 4);
        System.arraycopy("WEBP".getBytes(StandardCharsets.US_ASCII), 0, donnees, 8, 4);
        return donnees;
    }

    private static byte[] ftyp(String marque) {
        byte[] donnees = new byte[16];
        System.arraycopy("ftyp".getBytes(StandardCharsets.US_ASCII), 0, donnees, 4, 4);
        System.arraycopy(marque.getBytes(StandardCharsets.US_ASCII), 0, donnees, 8, 4);
        return donnees;
    }
}
