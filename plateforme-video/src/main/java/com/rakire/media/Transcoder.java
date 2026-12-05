package com.rakire.media;

import com.rakire.domain.enums.VideoQuality;

import java.net.URI;
import java.nio.file.Path;
import java.util.List;

/**
 * Transcodage des vidéos.
 *
 * <p>La source est une URI plutôt qu'un fichier : ffmpeg lit directement une URL signée du
 * stockage, sans que le serveur ait à rapatrier l'intégralité du fichier avant de commencer.
 *
 * <p>Interface séparée de son implémentation pour deux raisons : la logique d'orchestration
 * se teste sans lancer de processus, et un futur service de transcodage distant se
 * substituerait ici sans toucher au reste.
 */
public interface Transcoder {

    /** Lit les caractéristiques réelles du média. */
    MediaInfo probe(URI source);

    /**
     * Produit une variante HLS dans {@code outputDir}.
     *
     * @return les fichiers créés (playlist et segments), à déposer dans le stockage
     */
    List<Path> hls(URI source, VideoQuality quality, Path outputDir);

    /** Produit un fichier MP4 unique, pour les contenus servis par URL signée (R20). */
    Path mp4(URI source, VideoQuality quality, Path outputFile);

    /** Image fixe extraite près du début. */
    Path thumbnail(URI source, Path outputFile);

    /**
     * Extrait la piste audio, compressée pour la transcription.
     *
     * <p>Mono et faible débit : la transcription n'a pas besoin de mieux, et cela réduit
     * d'autant ce qui part chez un tiers — volume transféré, coût, et données personnelles
     * exposées.
     */
    Path extractAudio(URI source, Path outputFile);

    /**
     * Extrait la bande son réutilisable d'une vidéo.
     *
     * <p>Distinct de {@link #extractAudio} : celui-ci produit du mono 16 kHz destiné à la
     * transcription, inécoutable. Un son que d'autres créateurs vont reprendre doit rester
     * agréable à l'oreille.
     */
    Path extractSoundtrack(URI source, Path outputFile);
}
