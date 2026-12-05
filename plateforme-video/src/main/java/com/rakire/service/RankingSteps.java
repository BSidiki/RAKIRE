package com.rakire.service;

import com.rakire.domain.enums.RankingPeriod;
import com.rakire.domain.enums.RankingScope;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

/**
 * Le recalcul d'un classement, dans sa propre transaction.
 *
 * <p>Séparé de {@link RankingJob} pour que le proxy Spring s'applique : une méthode
 * {@code @Transactional} appelée depuis sa propre classe voit son annotation ignorée.
 * L'enjeu est réel ici — le recalcul <strong>efface puis réinsère</strong> une période, et
 * sans transaction ces deux ordres cessent d'être atomiques : un visiteur peut tomber sur
 * un palmarès vide entre les deux.
 */
@Component
public class RankingSteps {

    /**
     * Engagement daté, toutes sources confondues, ramené au niveau de la vidéo.
     *
     * <p>Trois agrégations réunies par {@code union all} plutôt que trois sous-requêtes
     * corrélées : chacune parcourt sa table une fois, au lieu d'une fois par vidéo.
     *
     * <p>Les partages n'y figurent pas — ils n'existent qu'en compteur, sans ligne datée —
     * ni les cadeaux, qui rendraient le classement achetable (R36).
     */
    private static final String ENGAGEMENT = """
            select video_id, count(*) * ? as points from view_events
             where created_at >= ? and created_at < ? group by video_id
            union all
            select video_id, count(*) * ? from likes
             where created_at >= ? and created_at < ? group by video_id
            union all
            select video_id, count(*) * ? from comments
             where created_at >= ? and created_at < ? and status = 'VISIBLE' group by video_id
            """;

    private final JdbcTemplate jdbc;
    private final RankingProperties properties;

    public RankingSteps(JdbcTemplate jdbc, RankingProperties properties) {
        this.jdbc = jdbc;
        this.properties = properties;
    }

    /**
     * Recalcule un classement, du premier jour de la période à maintenant.
     *
     * <p>Efface puis réinsère : une mise à jour ligne à ligne laisserait en place les
     * créateurs sortis du palmarès, figés à leur ancien rang.
     *
     * @return le nombre d'entrées inscrites
     */
    @Transactional
    public int recalculer(RankingScope portee, RankingPeriod periode, LocalDate debut) {
        LocalDate fin = finDe(periode, debut);

        jdbc.update("""
                delete from leaderboard_entries
                where scope = cast(? as ranking_scope)
                  and period = cast(? as ranking_period)
                  and period_start = ?
                """, portee.name(), periode.name(), debut);

        return portee == RankingScope.CITY
                ? insererParVille(periode, debut, fin)
                : insererParPays(periode, debut, fin);
    }

    /**
     * Palmarès d'une ville, sur la <strong>ville de publication de la vidéo</strong> et non
     * sur celle du créateur : c'est le sens donné à {@code videos.city_id} depuis V1. Un
     * créateur qui publie depuis deux villes peut donc figurer dans les deux palmarès, ce
     * qui est cohérent — ses vidéos y ont bien été vues.
     */
    private int insererParVille(RankingPeriod periode, LocalDate debut, LocalDate fin) {
        return jdbc.update("""
                insert into leaderboard_entries
                       (scope, city_id, country_code, period, period_start, user_id, rank, score)
                select 'CITY', t.city_id, t.country_code, cast(? as ranking_period), ?,
                       t.author_id, t.rang, t.score
                from (
                  select v.city_id,
                         c.country_code,
                         v.author_id,
                         sum(e.points)::bigint as score,
                         row_number() over (partition by v.city_id
                                            order by sum(e.points) desc, v.author_id) as rang
                  from videos v
                  join cities c on c.id = v.city_id
                  join (%s) e on e.video_id = v.id
                  where v.city_id is not null
                    and v.status = 'PUBLISHED'
                    and v.visibility = 'PUBLIC'
                  group by v.city_id, c.country_code, v.author_id
                ) t
                where t.rang <= ?
                """.formatted(ENGAGEMENT), parametres(periode, debut, fin));
    }

    /** Palmarès national, sur le pays déclaré par le créateur — une vidéo n'en porte pas. */
    private int insererParPays(RankingPeriod periode, LocalDate debut, LocalDate fin) {
        return jdbc.update("""
                insert into leaderboard_entries
                       (scope, city_id, country_code, period, period_start, user_id, rank, score)
                select 'COUNTRY', null, t.country_code, cast(? as ranking_period), ?,
                       t.author_id, t.rang, t.score
                from (
                  select u.country_code,
                         v.author_id,
                         sum(e.points)::bigint as score,
                         row_number() over (partition by u.country_code
                                            order by sum(e.points) desc, v.author_id) as rang
                  from videos v
                  join users u on u.id = v.author_id
                  join (%s) e on e.video_id = v.id
                  where u.country_code is not null
                    and v.status = 'PUBLISHED'
                    and v.visibility = 'PUBLIC'
                  group by u.country_code, v.author_id
                ) t
                where t.rang <= ?
                """.formatted(ENGAGEMENT), parametres(periode, debut, fin));
    }

    /**
     * Les paramètres, dans l'ordre où la requête les consomme : la période et son début
     * pour les colonnes insérées, puis trois fois (poids, début, fin) pour les trois
     * agrégations, enfin le nombre de places retenues.
     */
    private Object[] parametres(RankingPeriod periode, LocalDate debut, LocalDate fin) {
        return new Object[]{
                periode.name(), debut,
                properties.viewWeight(), debut, fin,
                properties.likeWeight(), debut, fin,
                properties.commentWeight(), debut, fin,
                properties.maxEntries()};
    }

    private static LocalDate finDe(RankingPeriod periode, LocalDate debut) {
        return periode == RankingPeriod.WEEK ? debut.plusWeeks(1) : debut.plusMonths(1);
    }
}
