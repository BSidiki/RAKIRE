package com.rakire.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Rafraîchit le score de classement des vidéos du fil « Pour toi ».
 *
 * <p>Le score combine l'engagement et une décroissance temporelle. Calculé à la lecture,
 * il interdisait tout index : chaque page du fil lisait alors toutes les vidéos publiques
 * du mois pour les trier (R24). Il est donc écrit en base, et cette classe est la seule à
 * le faire.
 *
 * <p><strong>Un recalcul en masse, pas un par vidéo.</strong> Le score de toutes les vidéos
 * de la fenêtre change à chaque instant qui passe, puisqu'il dépend de leur âge : les
 * mettre à jour une par une, au fil des likes, ne rattraperait jamais la décroissance.
 *
 * <p>Le décalage entre deux passages est sans conséquence visible : la décroissance divise
 * le score par l'âge en heures élevé à la puissance 1,5, si bien que quelques minutes ne
 * déplacent rien dans le classement. C'est ce qui permet de matérialiser le score sans
 * fausser le fil.
 */
@Component
public class FeedScoreJob {

    private static final Logger log = LoggerFactory.getLogger(FeedScoreJob.class);

    /**
     * La formule, en un seul endroit.
     *
     * <p>Les vues sont prises en logarithme : elles se comptent par milliers là où les
     * commentaires se comptent par dizaines, et sans cela elles écraseraient tout le reste.
     * Le {@code + 2} au dénominateur évite qu'une vidéo publiée à la seconde près obtienne
     * un score infini.
     *
     * <p><strong>Le premier terme est la prime de fraîcheur</strong> ({@code ?}, lié à
     * {@code app.feed.freshness-bonus}). Sans elle, une vidéo qui vient d'être publiée a
     * tous ses compteurs à zéro — et {@code ln(1)} vaut zéro — donc un score nul : le fil
     * ne montrait que ce qui avait déjà été vu ailleurs, et un créateur sans audience n'en
     * obtenait jamais (R27). Cette prime lui donne d'emblée le rang d'une vidéo modestement
     * appréciée, puis s'efface au même rythme que le reste : la décroissance s'applique à
     * tout le numérateur, si bien qu'une vidéo qui ne prend pas retombe d'elle-même.
     */
    private static final String FORMULE = """
            (? + like_count * 3 + comment_count * 2 + share_count * 5 + ln(view_count + 1))
            / power(extract(epoch from (now() - published_at)) / 3600 + 2, 1.5)
            """;

    private final JdbcTemplate jdbc;
    private final FeedProperties properties;

    public FeedScoreJob(JdbcTemplate jdbc, FeedProperties properties) {
        this.jdbc = jdbc;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${app.feed.rescore-interval}")
    public void rafraichir() {
        long debut = System.nanoTime();
        int misesAJour = recalculer();
        log.debug("Score du fil rafraîchi pour {} vidéo(s) en {} ms",
                misesAJour, (System.nanoTime() - debut) / 1_000_000);
    }

    /**
     * Recalcule le score de toutes les vidéos de la fenêtre.
     *
     * @return le nombre de vidéos mises à jour
     */
    public int recalculer() {
        return jdbc.update("""
                update videos
                set feed_score = %s, feed_scored_at = now()
                where status = 'PUBLISHED'
                  and visibility = 'PUBLIC'
                  and published_at is not null
                  and published_at > now() - make_interval(secs => ?)
                """.formatted(FORMULE),
                properties.freshnessBonus(),
                (double) properties.window().toSeconds());
    }
}
