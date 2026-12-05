package com.rakire.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Réglages des classements.
 *
 * <p>Les poids disent ce que la plateforme valorise, et se lisent les uns par rapport aux
 * autres : une vue vaut 1, si bien qu'un like en vaut {@code likeWeight} et un commentaire
 * {@code commentWeight}. Un commentaire coûte plus d'effort qu'un like, qui en coûte plus
 * qu'une vue — l'ordre des poids doit le refléter.
 *
 * @param viewWeight    poids d'un visionnage
 * @param likeWeight    poids d'un like
 * @param commentWeight poids d'un commentaire
 * @param maxEntries    nombre de places retenues par classement. Au-delà, personne ne
 *                      regarde, et tout garder ferait grossir la table à chaque période.
 */
@ConfigurationProperties(prefix = "app.ranking")
public record RankingProperties(int viewWeight, int likeWeight, int commentWeight, int maxEntries) {

    public RankingProperties {
        exigerPositif(viewWeight, "app.ranking.view-weight");
        exigerPositif(likeWeight, "app.ranking.like-weight");
        exigerPositif(commentWeight, "app.ranking.comment-weight");
        exigerPositif(maxEntries, "app.ranking.max-entries");
    }

    private static void exigerPositif(int valeur, String propriete) {
        if (valeur <= 0) {
            throw new IllegalStateException(propriete + " doit être positif");
        }
    }
}
