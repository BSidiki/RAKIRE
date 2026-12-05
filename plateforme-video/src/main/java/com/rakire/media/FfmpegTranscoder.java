package com.rakire.media;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rakire.domain.enums.VideoQuality;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/**
 * Transcodage par ffmpeg, lancé comme processus externe.
 *
 * <p>Les binaires sont désignés par configuration : l'image de production les installe, un
 * poste de développement peut les avoir ailleurs.
 */
@Component
public class FfmpegTranscoder implements Transcoder {

    private static final Logger log = LoggerFactory.getLogger(FfmpegTranscoder.class);

    private static final ObjectMapper JSON = new ObjectMapper();

    private final MediaProperties properties;

    public FfmpegTranscoder(MediaProperties properties) {
        this.properties = properties;
    }

    @Override
    public MediaInfo probe(URI source) {
        String sortie = executer(List.of(
                properties.ffprobePath(),
                "-v", "error",
                "-show_entries", "format=duration",
                "-show_entries", "stream=width,height,codec_name,codec_type",
                "-of", "json",
                entree(source)), Duration.ofMinutes(1));

        try {
            JsonNode racine = JSON.readTree(sortie);
            double secondes = racine.path("format").path("duration").asDouble(0);

            for (JsonNode flux : racine.path("streams")) {
                if ("video".equals(flux.path("codec_type").asText())) {
                    return new MediaInfo(
                            Duration.ofMillis(Math.round(secondes * 1000)),
                            flux.path("width").asInt(),
                            flux.path("height").asInt(),
                            flux.path("codec_name").asText(null),
                            codecAudio(racine),
                            true);
                }
            }
            // Aucun flux vidéo : un fichier audio ou arbitraire renommé en .mp4.
            return new MediaInfo(Duration.ofMillis(Math.round(secondes * 1000)), 0, 0,
                    null, codecAudio(racine), false);

        } catch (IOException e) {
            throw new ApiException(ErrorCode.TRANSCODING_FAILED, "Ce fichier n'a pas pu être analysé");
        }
    }

    @Override
    public List<Path> hls(URI source, VideoQuality quality, Path outputDir) {
        MediaProperties.Rung barreau = barreau(quality);
        String prefixe = quality.name().toLowerCase();
        Path playlist = outputDir.resolve(prefixe + ".m3u8");

        executer(commandeCommune(source, barreau, List.of(
                // Segments de 4 s : compromis habituel entre réactivité au changement de
                // qualité et nombre de requêtes, qui coûtent cher sur un réseau lent.
                "-hls_time", "4",
                "-hls_playlist_type", "vod",
                "-hls_segment_filename", outputDir.resolve(prefixe + "_%03d.ts").toString(),
                playlist.toString())), properties.transcodeTimeout());

        try (Stream<Path> fichiers = Files.list(outputDir)) {
            return fichiers.filter(f -> f.getFileName().toString().startsWith(prefixe))
                    .sorted()
                    .toList();
        } catch (IOException e) {
            throw new ApiException(ErrorCode.TRANSCODING_FAILED, "Le traitement de la vidéo a échoué");
        }
    }

    @Override
    public Path mp4(URI source, VideoQuality quality, Path outputFile) {
        executer(commandeCommune(source, barreau(quality), List.of(
                // faststart place l'index en tête : la lecture démarre sans attendre le
                // téléchargement complet, ce qui compte sur une connexion lente.
                "-movflags", "+faststart",
                outputFile.toString())), properties.transcodeTimeout());
        return outputFile;
    }

    @Override
    public Path thumbnail(URI source, Path outputFile) {
        executer(List.of(
                properties.ffmpegPath(), "-y",
                // Une seconde après le début : la toute première image est souvent noire.
                "-ss", "1",
                "-i", entree(source),
                "-frames:v", "1",
                "-vf", "scale=-2:480",
                outputFile.toString()), Duration.ofMinutes(2));
        return outputFile;
    }

    /**
     * Ce que ffmpeg attend en entrée.
     *
     * <p>Une URL HTTP est passée telle quelle — c'est le cas courant, ffmpeg lisant
     * directement l'URL signée du stockage. Une URI {@code file:} est en revanche convertie
     * en chemin : sous Windows, ffmpeg refuse la forme {@code file:///C:/...} et signale un
     * fichier introuvable.
     */
    @Override
    public Path extractAudio(URI source, Path outputFile) {
        executer(List.of(
                properties.ffmpegPath(), "-y",
                "-i", entree(source),
                "-vn",                      // pas de vidéo : seule la parole nous intéresse
                "-ac", "1",                 // mono
                "-ar", "16000",             // 16 kHz : au-delà, la transcription n'y gagne rien
                "-b:a", "32k",
                outputFile.toString()), properties.transcodeTimeout());
        return outputFile;
    }

    /**
     * Débit de la bande son réutilisable. 128 kbit/s en AAC stéréo : au-dessous la reprise
     * s'entend, au-dessus le fichier pèse sans gain audible sur un téléphone.
     */
    private static final String DEBIT_SON = "128k";

    @Override
    public Path extractSoundtrack(URI source, Path outputFile) {
        executer(List.of(
                properties.ffmpegPath(), "-y",
                "-i", entree(source),
                "-vn",
                "-c:a", "aac",
                "-b:a", DEBIT_SON,
                outputFile.toString()), properties.transcodeTimeout());
        return outputFile;
    }

    private static String entree(URI source) {
        return "file".equalsIgnoreCase(source.getScheme())
                ? Path.of(source).toString()
                : source.toString();
    }

    private static String codecAudio(JsonNode racine) {
        for (JsonNode flux : racine.path("streams")) {
            if ("audio".equals(flux.path("codec_type").asText())) {
                return flux.path("codec_name").asText(null);
            }
        }
        return null;
    }

    private List<String> commandeCommune(URI source, MediaProperties.Rung barreau, List<String> sortie) {
        List<String> commande = new ArrayList<>(List.of(
                properties.ffmpegPath(), "-y",
                "-i", entree(source),
                // -2 garde le rapport d'origine en forçant une largeur paire, que H.264 exige.
                "-vf", "scale=-2:" + barreau.height(),
                "-c:v", "libx264",
                "-b:v", barreau.bitrateKbps() + "k",
                "-maxrate", barreau.bitrateKbps() + "k",
                "-bufsize", (barreau.bitrateKbps() * 2) + "k",
                // veryfast : le temps de transcodage compte plus que quelques pourcents de
                // taille, d'autant que le débit est déjà plafonné.
                "-preset", "veryfast",
                "-profile:v", "main",
                "-c:a", "aac",
                "-b:a", "64k",
                "-ac", "2"));
        commande.addAll(sortie);
        return commande;
    }

    private MediaProperties.Rung barreau(VideoQuality quality) {
        MediaProperties.Rung barreau = properties.ladder().get(quality);
        if (barreau == null) {
            throw new IllegalArgumentException("Qualité absente de la configuration : " + quality);
        }
        return barreau;
    }

    /** Lance le processus, attend sa fin, et échoue proprement sur erreur ou dépassement. */
    private String executer(List<String> commande, Duration delai) {
        Process processus = null;
        try {
            processus = new ProcessBuilder(commande).redirectErrorStream(true).start();

            String sortie = new String(processus.getInputStream().readAllBytes(), StandardCharsets.UTF_8);

            if (!processus.waitFor(delai.toMillis(), TimeUnit.MILLISECONDS)) {
                processus.destroyForcibly();
                log.error("ffmpeg dépassé le délai de {} : {}", delai, commande.get(0));
                throw new ApiException(ErrorCode.TRANSCODING_FAILED, "Le traitement de la vidéo a échoué");
            }
            if (processus.exitValue() != 0) {
                // La sortie de ffmpeg est verbeuse ; on ne garde que la fin, la plus parlante.
                log.error("ffmpeg a échoué (code {}) : {}", processus.exitValue(), fin(sortie));
                throw new ApiException(ErrorCode.TRANSCODING_FAILED, "Le traitement de la vidéo a échoué");
            }
            return sortie;

        } catch (IOException e) {
            log.error("ffmpeg introuvable ou illisible ({}) : {}", commande.get(0), e.getMessage());
            throw new ApiException(ErrorCode.TRANSCODING_FAILED, "Le traitement de la vidéo a échoué");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            if (processus != null) {
                processus.destroyForcibly();
            }
            throw new ApiException(ErrorCode.TRANSCODING_FAILED, "Le traitement de la vidéo a été interrompu");
        }
    }

    private static String fin(String sortie) {
        int maximum = 800;
        return sortie.length() <= maximum ? sortie : sortie.substring(sortie.length() - maximum);
    }
}
