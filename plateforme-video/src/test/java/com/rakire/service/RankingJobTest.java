package com.rakire.service;

import com.rakire.domain.common.City;
import com.rakire.domain.enums.RankingPeriod;
import com.rakire.domain.enums.RankingScope;
import com.rakire.domain.enums.VideoStatus;
import com.rakire.domain.enums.VideoVisibility;
import com.rakire.domain.ranking.LeaderboardEntry;
import com.rakire.domain.user.User;
import com.rakire.domain.video.Video;
import com.rakire.repository.CityRepository;
import com.rakire.repository.UserRepository;
import com.rakire.repository.VideoRepository;
import com.rakire.support.PostgresTestcontainer;
import com.rakire.support.TestSecrets;
import com.rakire.support.TestUsers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Le calcul des classements.
 *
 * <p>Contre une vraie base : tout le travail est fait en SQL — fenêtrage, agrégation de
 * trois tables, partitionnement de {@code view_events}. Une doublure ne vérifierait rien.
 */
@SpringBootTest
@Import(PostgresTestcontainer.class)
class RankingJobTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @Autowired
    RankingJob job;

    @Autowired
    RankingService classements;

    @Autowired
    VideoRepository videos;

    @Autowired
    UserRepository users;

    @Autowired
    CityRepository cities;

    @Autowired
    JdbcTemplate jdbc;

    private LocalDate debut;
    private City ville;

    @BeforeEach
    void setUp() {
        debut = RankingJob.debutDe(RankingPeriod.WEEK, LocalDate.now());
        ville = ville("Ville " + UUID.randomUUID());
    }

    @Test
    @DisplayName("Le créateur le plus suivi de la semaine arrive premier")
    void classeParEngagement() {
        User discret = TestUsers.active(users);
        User populaire = TestUsers.active(users);
        vues(publiee(discret, ville), 5);
        vues(publiee(populaire, ville), 50);

        job.recalculer(RankingScope.CITY, RankingPeriod.WEEK, debut);

        List<LeaderboardEntry> palmares = palmaresDeLaVille();
        assertThat(palmares.get(0).getUserId()).isEqualTo(populaire.getId());
        assertThat(palmares.get(0).getRank()).isEqualTo(1);
    }

    @Test
    @DisplayName("Un commentaire pèse plus qu'un like, qui pèse plus qu'une vue")
    void poidsRelatifs() {
        // Les poids disent ce que la plateforme valorise : plus l'acte coûte d'effort,
        // plus il compte.
        User parLesVues = TestUsers.active(users);
        User parLesCommentaires = TestUsers.active(users);
        vues(publiee(parLesVues, ville), 15);
        commentaires(publiee(parLesCommentaires, ville), 1);

        job.recalculer(RankingScope.CITY, RankingPeriod.WEEK, debut);

        // 1 commentaire = 20 points, 15 vues = 15 points.
        assertThat(palmaresDeLaVille().get(0).getUserId()).isEqualTo(parLesCommentaires.getId());
    }

    @Test
    @DisplayName("L'engagement d'avant la période ne compte pas")
    void horsPeriodeIgnore() {
        // C'est tout l'intérêt d'un classement hebdomadaire : les compteurs cumulés des
        // vidéos ne sauraient pas découper le temps.
        User createur = TestUsers.active(users);
        Video video = publiee(createur, ville);
        vuesA(video, 40, debut.minusDays(3).atStartOfDay().toInstant(java.time.ZoneOffset.UTC));

        job.recalculer(RankingScope.CITY, RankingPeriod.WEEK, debut);

        assertThat(palmaresDeLaVille()).isEmpty();
    }

    @Test
    @DisplayName("Un recalcul remplace le classement au lieu de s'y ajouter")
    void recalculRemplace() {
        // Une mise à jour ligne à ligne laisserait en place les créateurs sortis du
        // palmarès, figés à leur ancien rang.
        User createur = TestUsers.active(users);
        vues(publiee(createur, ville), 10);

        job.recalculer(RankingScope.CITY, RankingPeriod.WEEK, debut);
        job.recalculer(RankingScope.CITY, RankingPeriod.WEEK, debut);

        assertThat(palmaresDeLaVille()).hasSize(1);
    }

    @Test
    @DisplayName("Une vidéo qui n'est pas publique ne fait gagner aucun point")
    void videoPriveeIgnoree() {
        User createur = TestUsers.active(users);
        Video privee = publiee(createur, ville);
        privee.setVisibility(VideoVisibility.PRIVATE);
        videos.save(privee);
        vues(privee, 30);

        job.recalculer(RankingScope.CITY, RankingPeriod.WEEK, debut);

        assertThat(palmaresDeLaVille()).isEmpty();
    }

    @Test
    @DisplayName("Le classement national s'appuie sur le pays du créateur")
    void classementNational() {
        // Une vidéo ne porte pas de pays : seule la ville de publication est connue.
        User createur = TestUsers.active(users);
        vues(publiee(createur, ville), 25);

        job.recalculer(RankingScope.COUNTRY, RankingPeriod.WEEK, debut);

        assertThat(classements.parPays("BF", RankingPeriod.WEEK, debut, 100).entries())
                .extracting(LeaderboardEntry::getUserId)
                .contains(createur.getId());
    }

    @Test
    @DisplayName("Une période sans activité renvoie un classement vide, pas une erreur")
    void periodeVide() {
        RankingService.Leaderboard vide =
                classements.parVille(ville.getId(), RankingPeriod.WEEK, debut.minusWeeks(10), 50);

        assertThat(vide.entries()).isEmpty();
        assertThat(vide.periodStart()).isEqualTo(debut.minusWeeks(10));
    }

    // ------------------------------------------------------------------

    private List<LeaderboardEntry> palmaresDeLaVille() {
        return classements.parVille(ville.getId(), RankingPeriod.WEEK, debut, 100).entries();
    }

    private City ville(String nom) {
        City c = new City();
        c.setName(nom);
        c.setCountryCode("BF");
        return cities.save(c);
    }

    private Video publiee(User auteur, City ville) {
        Video v = new Video();
        v.setAuthor(auteur);
        v.setOriginalKey("uploads/" + auteur.getId() + "/video/" + UUID.randomUUID());
        v.setStatus(VideoStatus.PUBLISHED);
        v.setVisibility(VideoVisibility.PUBLIC);
        v.setPublishedAt(Instant.now());
        v.setCity(ville);
        return videos.save(v);
    }

    private void vues(Video video, int combien) {
        vuesA(video, combien, Instant.now().minus(1, ChronoUnit.HOURS));
    }

    /** Écriture directe : {@code view_events} est partitionnée et n'est pas mappée en JPA. */
    private void vuesA(Video video, int combien, Instant quand) {
        for (int i = 0; i < combien; i++) {
            jdbc.update("insert into view_events (video_id, user_id, watch_ms, created_at) "
                    + "values (?, null, 3000, ?)", video.getId(), java.sql.Timestamp.from(quand));
        }
    }

    private void commentaires(Video video, int combien) {
        for (int i = 0; i < combien; i++) {
            User auteur = TestUsers.active(users);
            jdbc.update("insert into comments (video_id, user_id, content, created_at) "
                            + "values (?, ?, ?, ?)",
                    video.getId(), auteur.getId(), "Bravo " + i,
                    java.sql.Timestamp.from(Instant.now().minus(1, ChronoUnit.HOURS)));
        }
    }
}
