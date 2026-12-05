package com.rakire.transcription;

import java.util.Arrays;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Utilitaires WebVTT. */
public final class WebVtt {

    /** Ligne de repère temporel : « 00:00:01.000 --> 00:00:04.000 ». */
    private static final String REPERE = "-->";

    /** Numéro de cue isolé sur sa ligne. */
    private static final Pattern NUMERO_DE_CUE = Pattern.compile("^\\d+$");

    private static final Pattern FIN_DE_LIGNE = Pattern.compile("\\R");

    private WebVtt() {
    }

    /**
     * Extrait le texte continu d'un fichier WebVTT, sans les repères temporels.
     *
     * <p>Alimente {@code videos.transcript}, utile à la recherche et à la modération
     * assistée : demander deux fois la même transcription au fournisseur, une fois
     * horodatée et une fois en texte, coûterait deux fois le prix pour rien.
     */
    public static String texteSeul(String vtt) {
        if (vtt == null || vtt.isBlank()) {
            return null;
        }
        String texte = Arrays.stream(FIN_DE_LIGNE.split(vtt))
                .map(String::trim)
                .filter(ligne -> !ligne.isEmpty())
                .filter(ligne -> !ligne.startsWith("WEBVTT"))
                .filter(ligne -> !ligne.startsWith("NOTE"))
                .filter(ligne -> !ligne.contains(REPERE))
                .filter(ligne -> !NUMERO_DE_CUE.matcher(ligne).matches())
                .collect(Collectors.joining(" "));
        return texte.isBlank() ? null : texte;
    }
}
