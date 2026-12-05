package com.rakire.moderation;

import com.rakire.domain.enums.ModerationDecision;

import java.util.Optional;

/**
 * Analyse automatique d'un texte ; une implémentation par fournisseur.
 *
 * <p><strong>Elle ne décide de rien</strong> (règle 4.6). Son avis renseigne la file des
 * modérateurs, pour qu'ils commencent par ce qui a le plus de chances d'être grave. La
 * suppression, la suspension et le bannissement restent des actes humains.
 *
 * <p>C'est d'autant plus vrai ici que la plateforme repose sur la <strong>rakiré</strong> :
 * une taquinerie rituelle entre alliances reconnues a toutes les apparences du harcèlement
 * pour un classificateur généraliste, entraîné ailleurs et sur d'autres usages. Le suivre
 * aveuglément reviendrait à supprimer ce qui fait l'identité du service.
 */
public interface ContentModerator {

    /**
     * Donne un avis sur un texte.
     *
     * @return l'avis, ou vide si aucun fournisseur n'est configuré ou joignable. Une
     *         absence d'avis n'est <strong>pas</strong> un feu vert : elle signifie
     *         seulement que la file n'est pas pré-triée.
     */
    Optional<Avis> analyser(String texte);

    /**
     * @param decision  ce que le fournisseur suggère
     * @param categorie catégorie la plus saillante, telle qu'il la nomme, pour aider le
     *                  modérateur à comprendre d'où vient l'alerte
     */
    record Avis(ModerationDecision decision, String categorie) {}
}
