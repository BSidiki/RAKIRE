package com.rakire.transcription;

import java.nio.file.Path;

/**
 * Transcription automatique de la piste audio d'une vidéo.
 *
 * <p>Un fournisseur par famille de langues : aucun n'est universel, et la plateforme vise
 * précisément des langues — mooré, dioula — que les services commerciaux ne couvrent pas.
 * Le choix se fait sur la langue déclarée de la vidéo, de sorte qu'ajouter un fournisseur
 * auto-hébergé pour ces langues ne demandera qu'une classe de plus.
 *
 * <p>Conformément à la règle 4.6 du CLAUDE.md, l'appel part toujours du backend : l'app
 * mobile ne connaît ni le fournisseur ni la clé.
 */
public interface TranscriptionProvider {

    /** Nom court, pour les journaux et la configuration. */
    String name();

    /** Ce fournisseur couvre-t-il cette langue ? */
    boolean supports(String language);

    /**
     * Transcrit un fichier audio.
     *
     * @param audio    piste extraite et compressée en amont, jamais la vidéo entière
     * @param language langue déclarée, transmise au fournisseur pour l'aider
     * @throws com.rakire.error.ApiException si la transcription échoue
     */
    Transcription transcribe(Path audio, String language);

    /**
     * Résultat d'une transcription.
     *
     * @param vtt  sous-titres horodatés au format WebVTT, ou null si le fournisseur ne
     *             sait pas horodater — le champ {@code subtitles} reste alors vide
     * @param text texte continu, destiné à {@code videos.transcript} : sert à la recherche
     *             et à la modération assistée, même sans sous-titres
     */
    record Transcription(String vtt, String text) {

        public boolean aDesSousTitres() {
            return vtt != null && !vtt.isBlank();
        }
    }
}
