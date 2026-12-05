package com.rakire.media;

import com.rakire.domain.enums.VideoQuality;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Réglages du traitement des médias.
 *
 * <p>Les chemins de ffmpeg et ffprobe sont configurables : l'image de production les
 * installe dans le système, un poste de développement peut les avoir ailleurs, et aucun
 * code ne doit dépendre d'un emplacement.
 *
 * @param baseUrl          URL publique du bucket média, servie par le CDN
 * @param transcodeTimeout au-delà, le processus est tué : un fichier corrompu peut faire
 *                         tourner ffmpeg indéfiniment
 * @param maxDuration      durée acceptée. La plateforme publie des vidéos courtes ; cette
 *                         borne protège aussi le coût de transcodage
 * @param ladder           qualités produites, du plus léger au plus lourd
 */
@ConfigurationProperties(prefix = "app.media")
public record MediaProperties(
        String baseUrl,
        String ffmpegPath,
        String ffprobePath,
        Duration transcodeTimeout,
        Duration maxDuration,
        Map<VideoQuality, Rung> ladder
) {

    public MediaProperties {
        exiger(baseUrl, "app.media.base-url");
        exiger(ffmpegPath, "app.media.ffmpeg-path");
        exiger(ffprobePath, "app.media.ffprobe-path");
        exiger(transcodeTimeout, "app.media.transcode-timeout");
        exiger(maxDuration, "app.media.max-duration");
        exiger(ladder, "app.media.ladder");
        if (ladder.isEmpty()) {
            throw new IllegalStateException("app.media.ladder est vide : aucune vidéo ne serait lisible");
        }
    }

    /**
     * @param height     hauteur cible ; la largeur suit le rapport d'origine
     * @param bitrateKbps débit visé. Volontairement bas : le public vise des connexions
     *                   lentes et chères, et la qualité la plus légère doit rester regardable
     */
    public record Rung(int height, int bitrateKbps) {
        public Rung {
            if (height <= 0 || bitrateKbps <= 0) {
                throw new IllegalStateException("Hauteur et débit doivent être positifs");
            }
        }
    }

    /** Qualités applicables à une vidéo : jamais au-dessus de sa définition d'origine. */
    public List<VideoQuality> qualitesPour(int hauteurSource) {
        return ladder.entrySet().stream()
                .filter(e -> e.getValue().height() <= hauteurSource)
                .map(Map.Entry::getKey)
                .sorted()
                .toList();
    }

    private static void exiger(Object valeur, String propriete) {
        Objects.requireNonNull(valeur, () -> "Propriété manquante : " + propriete);
        if (valeur instanceof String texte && texte.isBlank()) {
            throw new IllegalStateException("Propriété vide : " + propriete);
        }
    }
}
