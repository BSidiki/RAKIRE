package com.rakire.service;

import com.rakire.domain.video.Hashtag;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extraction et normalisation des hashtags.
 *
 * <p>La normalisation elle-même appartient à l'entité {@link Hashtag}, qui porte déjà la
 * règle : minuscules et « # » retiré. Sans elle, {@code #Ouaga} et {@code #ouaga} seraient
 * deux tendances distinctes, ce qui fausserait les classements et diviserait l'audience d'un
 * même sujet.
 *
 * <p>Les lettres accentuées sont acceptées : le français est la langue principale de la
 * plateforme, et interdire les accents obligerait à écrire « #decouverte ».
 */
public final class Hashtags {

    /** Le « # » est facultatif : l'app peut envoyer une liste déjà nettoyée. */
    private static final Pattern DANS_LE_TEXTE = Pattern.compile("#([\\p{L}\\p{N}_]{1,100})");

    private static final Pattern VALIDE = Pattern.compile("^[\\p{L}\\p{N}_]{1,100}$");

    /** Au-delà, il ne s'agit plus de catégoriser mais de tenter d'apparaître partout. */
    private static final int MAXIMUM = 30;

    private Hashtags() {
    }

    /** Hashtags présents dans une légende. */
    public static List<String> extraireDe(String caption) {
        if (caption == null) {
            return List.of();
        }
        Set<String> trouves = new LinkedHashSet<>();
        Matcher m = DANS_LE_TEXTE.matcher(caption);
        while (m.find() && trouves.size() < MAXIMUM) {
            trouves.add(normaliser(m.group(1)));
        }
        return List.copyOf(trouves);
    }

    /**
     * Nettoie une liste fournie par le client : doublons et entrées invalides écartés,
     * normalisation déléguée à l'entité.
     */
    public static List<String> nettoyer(List<String> fournis) {
        if (fournis == null) {
            return List.of();
        }
        Set<String> propres = new LinkedHashSet<>();
        for (String brut : fournis) {
            if (brut == null) {
                continue;
            }
            String tag = normaliser(brut);
            if (VALIDE.matcher(tag).matches() && propres.size() < MAXIMUM) {
                propres.add(tag);
            }
        }
        return List.copyOf(propres);
    }

    private static String normaliser(String tag) {
        return Hashtag.normalize(tag);
    }
}
