package com.rakire.media;

import com.rakire.domain.enums.VideoQuality;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Transcodage réel, contre le ffmpeg de la machine.
 *
 * <p>La vidéo d'essai est fabriquée par ffmpeg lui-même : pas de binaire à versionner, et le
 * test reste lisible.
 *
 * <p>Ignoré si ffmpeg est introuvable, plutôt que rouge : un poste sans ffmpeg doit pouvoir
 * lancer le reste de la suite. Mais un test ignoré ne prouve rien — la construction de
 * référence doit disposer de ffmpeg.
 */
@EnabledIf("ffmpegDisponible")
class FfmpegTranscoderTest {

    private static final String FFMPEG = cheminDe("ffmpeg");
    private static final String FFPROBE = cheminDe("ffprobe");

    private static FfmpegTranscoder transcoder;

    @BeforeAll
    static void preparer() {
        transcoder = new FfmpegTranscoder(proprietes());
    }

    @Test
    @DisplayName("ffprobe lit la durée et les dimensions réelles")
    void litLesCaracteristiquesReelles(@TempDir Path dossier) throws Exception {
        Path source = videoDEssai(dossier, 3, 640, 480);

        MediaInfo info = transcoder.probe(source.toUri());

        assertThat(info.hasVideo()).isTrue();
        assertThat(info.width()).isEqualTo(640);
        assertThat(info.height()).isEqualTo(480);
        assertThat(info.duration()).isCloseTo(Duration.ofSeconds(3), Duration.ofMillis(500));
    }

    @Test
    @DisplayName("Un fichier sans flux vidéo est détecté, quel que soit son nom")
    void detecteUnFichierSansVideo(@TempDir Path dossier) throws Exception {
        // Le cas que R18 vise : le Content-Type annoncé par le client ne prouve rien.
        Path audio = dossier.resolve("piege.mp4");
        lancer(List.of(FFMPEG, "-y", "-f", "lavfi", "-i", "sine=frequency=440:duration=2",
                "-c:a", "aac", audio.toString()));

        MediaInfo info = transcoder.probe(audio.toUri());

        assertThat(info.hasVideo())
                .as("un fichier audio renommé en .mp4 ne doit pas passer pour une vidéo")
                .isFalse();
    }

    @Test
    @DisplayName("Le transcodage HLS produit une playlist et ses segments")
    void produitDuHls(@TempDir Path dossier) throws Exception {
        Path source = videoDEssai(dossier, 6, 1280, 720);
        Path sortie = Files.createDirectory(dossier.resolve("sortie"));

        List<Path> fichiers = transcoder.hls(source.toUri(), VideoQuality.Q240, sortie);

        assertThat(fichiers).isNotEmpty();
        Path playlist = fichiers.stream()
                .filter(f -> f.getFileName().toString().endsWith(".m3u8"))
                .findFirst().orElseThrow();

        String contenu = Files.readString(playlist, StandardCharsets.UTF_8);
        assertThat(contenu).startsWith("#EXTM3U").contains("#EXT-X-ENDLIST");
        assertThat(fichiers).anyMatch(f -> f.getFileName().toString().endsWith(".ts"));

        // La hauteur demandée est respectée, et la largeur reste paire comme H.264 l'exige.
        MediaInfo produit = transcoder.probe(
                fichiers.stream().filter(f -> f.toString().endsWith(".ts")).findFirst().orElseThrow().toUri());
        assertThat(produit.height()).isEqualTo(240);
        assertThat(produit.width() % 2).isZero();
    }

    @Test
    @DisplayName("Le transcodage MP4 produit un fichier unique lisible")
    void produitDuMp4(@TempDir Path dossier) throws Exception {
        // Forme retenue pour les vidéos non publiques, dont les segments HLS ne pourraient
        // pas être signés (R20).
        Path source = videoDEssai(dossier, 3, 640, 480);

        Path sortie = transcoder.mp4(source.toUri(), VideoQuality.Q240, dossier.resolve("prive.mp4"));

        assertThat(Files.size(sortie)).isPositive();
        assertThat(transcoder.probe(sortie.toUri()).height()).isEqualTo(240);
    }

    @Test
    @DisplayName("La miniature est une image exploitable")
    void produitUneMiniature(@TempDir Path dossier) throws Exception {
        Path source = videoDEssai(dossier, 3, 640, 480);

        Path vignette = transcoder.thumbnail(source.toUri(), dossier.resolve("thumb.jpg"));

        assertThat(Files.size(vignette)).isPositive();
        byte[] entete = Files.readAllBytes(vignette);
        assertThat(entete[0] & 0xFF).as("signature JPEG").isEqualTo(0xFF);
        assertThat(entete[1] & 0xFF).isEqualTo(0xD8);
    }

    @Test
    @DisplayName("Un fichier illisible échoue proprement, sans détail technique pour le client")
    void echoueProprement(@TempDir Path dossier) throws Exception {
        Path corrompu = dossier.resolve("corrompu.mp4");
        Files.writeString(corrompu, "ceci n'est pas une video");

        assertThatThrownBy(() -> transcoder.probe(corrompu.toUri()))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> {
                    assertThat(((ApiException) e).getCode()).isEqualTo(ErrorCode.TRANSCODING_FAILED);
                    assertThat(e.getMessage()).doesNotContain("ffprobe").doesNotContain(dossier.toString());
                });
    }

    // ------------------------------------------------------------------

    /** Mire colorée avec un son, de la durée et des dimensions demandées. */
    private static Path videoDEssai(Path dossier, int secondes, int largeur, int hauteur) throws Exception {
        Path fichier = dossier.resolve("source-" + largeur + "x" + hauteur + ".mp4");
        if (Files.exists(fichier)) {
            return fichier;
        }
        lancer(List.of(FFMPEG, "-y",
                "-f", "lavfi", "-i", "testsrc=size=" + largeur + "x" + hauteur + ":rate=25:duration=" + secondes,
                "-f", "lavfi", "-i", "sine=frequency=440:duration=" + secondes,
                "-c:v", "libx264", "-preset", "ultrafast", "-pix_fmt", "yuv420p",
                "-c:a", "aac", "-shortest",
                fichier.toString()));
        return fichier;
    }

    private static void lancer(List<String> commande) throws Exception {
        Process p = new ProcessBuilder(commande).redirectErrorStream(true).start();
        String sortie = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (p.waitFor() != 0) {
            throw new IllegalStateException("Préparation du test échouée : " + sortie);
        }
    }

    private static MediaProperties proprietes() {
        return new MediaProperties("http://localhost:8333/rakire-media", FFMPEG, FFPROBE,
                Duration.ofMinutes(5), Duration.ofMinutes(3),
                Map.of(VideoQuality.Q240, new MediaProperties.Rung(240, 400),
                        VideoQuality.Q480, new MediaProperties.Rung(480, 800),
                        VideoQuality.Q720, new MediaProperties.Rung(720, 1500)));
    }

    /**
     * Cherche le binaire sur le PATH, puis à l'emplacement de WinGet : une installation
     * fraîche n'est pas encore dans le PATH des processus déjà lancés.
     */
    private static String cheminDe(String binaire) {
        Path winget = Path.of(System.getProperty("user.home"),
                "AppData", "Local", "Microsoft", "WinGet", "Links", binaire + ".exe");
        return Files.isExecutable(winget) ? winget.toString() : binaire;
    }

    static boolean ffmpegDisponible() {
        try {
            Process p = new ProcessBuilder(List.of(FFMPEG, "-version")).redirectErrorStream(true).start();
            p.getInputStream().readAllBytes();
            return p.waitFor() == 0;
        } catch (IOException | InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
