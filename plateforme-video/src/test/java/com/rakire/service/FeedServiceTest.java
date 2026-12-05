package com.rakire.service;

import com.rakire.domain.common.City;
import com.rakire.domain.enums.VideoQuality;
import com.rakire.domain.enums.VideoStatus;
import com.rakire.domain.enums.VideoVisibility;
import com.rakire.domain.user.User;
import com.rakire.domain.video.Video;
import com.rakire.domain.video.VideoRendition;
import com.rakire.domain.video.VideoRenditionId;
import com.rakire.repository.CityRepository;
import com.rakire.repository.UserRepository;
import com.rakire.repository.VideoRenditionRepository;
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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Le classement du fil « Pour toi ».
 *
 * <p>Contre une vraie base : le score s'appuie sur {@code ln} et {@code power} en SQL, donc
 * une doublure ne vérifierait rien de ce qui compte.
 */
@SpringBootTest
@Import(PostgresTestcontainer.class)
class FeedServiceTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @Autowired
    FeedService feeds;

    @Autowired
    VideoRepository videos;

    @Autowired
    VideoRenditionRepository renditions;

    @Autowired
    UserRepository users;

    @Autowired
    CityRepository cities;

    @Autowired
    FeedScoreJob scores;

    @Autowired
    VideoRenditionRepository renditionsPourFil;

    @Autowired
    FeedProperties reglagesDuFil;

    private User spectateur;

    @BeforeEach
    void setUp() {
        spectateur = TestUsers.active(users);
    }

    @Test
    @DisplayName("À âge égal, la vidéo la plus engageante passe devant")
    void classeParEngagement() {
        User auteur = TestUsers.active(users);
        Video tiede = publiee(auteur, VideoVisibility.PUBLIC, heures(2), 10, 0, 0, null);
        Video populaire = publiee(auteur, VideoVisibility.PUBLIC, heures(2), 500, 50, 20, null);

        List<UUID> ordre = ids(feeds.pourToi(spectateur.getId(), null, 20));

        assertThat(ordre.indexOf(populaire.getId()))
                .as("l'engagement doit primer à âge égal")
                .isLessThan(ordre.indexOf(tiede.getId()));
    }

    @Test
    @DisplayName("À engagement égal, la vidéo la plus récente passe devant")
    void classeParRecence() {
        // Sans décroissance, le fil se figerait sur les succès du mois.
        User auteur = TestUsers.active(users);
        Video ancienne = publiee(auteur, VideoVisibility.PUBLIC, heures(240), 100, 10, 5, null);
        Video recente = publiee(auteur, VideoVisibility.PUBLIC, heures(1), 100, 10, 5, null);

        // Sur les scores, et non sur l'ordre rendu : les classes de test partagent une
        // base, et une vidéo de dix jours ne tient pas dans la première page du fil
        // qu'elles alimentent toutes. Comparer les deux scores dit exactement ce que ce
        // test veut dire, sans dépendre du reste.
        assertThat(scoreDe(recente)).isGreaterThan(scoreDe(ancienne));
    }

    /** Score matérialisé, relu en base après le passage de {@link FeedScoreJob}. */
    private double scoreDe(Video video) {
        return videos.findById(video.getId()).orElseThrow().getFeedScore();
    }

    @Test
    @DisplayName("Une vidéo de ma ville remonte face à une vidéo équivalente d'ailleurs")
    void bonusLocal() {
        // C'est ce qui distingue la plateforme : sans ce bonus, le fil serait générique.
        City ouaga = ville("Ouagadougou");
        City bobo = ville("Bobo-Dioulasso");
        spectateur.setCity(ouaga);
        users.save(spectateur);

        User auteur = TestUsers.active(users);
        Video ailleurs = publiee(auteur, VideoVisibility.PUBLIC, heures(3), 100, 10, 5, bobo);
        Video chezMoi = publiee(auteur, VideoVisibility.PUBLIC, heures(3), 100, 10, 5, ouaga);

        List<UUID> ordre = ids(feeds.pourToi(spectateur.getId(), null, 20));

        assertThat(ordre.indexOf(chezMoi.getId())).isLessThan(ordre.indexOf(ailleurs.getId()));
    }

    @Test
    @DisplayName("Mes propres vidéos ne m'apparaissent pas dans « Pour toi »")
    void excluMesVideos() {
        Video mienne = publiee(spectateur, VideoVisibility.PUBLIC, heures(1), 100, 10, 5, null);

        assertThat(ids(feeds.pourToi(spectateur.getId(), null, 20))).doesNotContain(mienne.getId());
    }

    @Test
    @DisplayName("Les vidéos non publiques et non publiées sont exclues")
    void excluLesNonPubliques() {
        User auteur = TestUsers.active(users);
        Video privee = publiee(auteur, VideoVisibility.PRIVATE, heures(1), 100, 10, 5, null);
        Video abonnes = publiee(auteur, VideoVisibility.FOLLOWERS, heures(1), 100, 10, 5, null);
        Video enTraitement = publiee(auteur, VideoVisibility.PUBLIC, heures(1), 100, 10, 5, null);
        enTraitement.setStatus(VideoStatus.PROCESSING);
        videos.save(enTraitement);

        List<UUID> ordre = ids(feeds.pourToi(spectateur.getId(), null, 20));

        assertThat(ordre).doesNotContain(privee.getId(), abonnes.getId(), enTraitement.getId());
    }

    @Test
    @DisplayName("La pagination ne renvoie pas deux fois la même vidéo")
    void paginationCoherente() {
        User auteur = TestUsers.active(users);
        for (int i = 0; i < 6; i++) {
            publiee(auteur, VideoVisibility.PUBLIC, heures(i + 1), 10 * (i + 1), i, i, null);
        }

        FeedService.Page premiere = feeds.pourToi(spectateur.getId(), null, 3);
        assertThat(premiere.hasMore()).isTrue();

        String[] parties = com.rakire.graphql.Cursors.decode(premiere.nextCursor(), 2);
        FeedService.Page seconde = feeds.pourToi(spectateur.getId(),
                new FeedService.ScoreCursor(Double.valueOf(parties[0]), UUID.fromString(parties[1])), 3);

        assertThat(ids(seconde)).doesNotContainAnyElementsOf(ids(premiere));
    }

    @Test
    @DisplayName("Une vidéo qui vient d'être publiée entre dans le fil")
    void videoNeuveEntreDansLeFil() {
        // Sans prime de fraîcheur, ses compteurs à zéro lui donnent un score nul, et
        // ln(1) vaut zéro : le fil ne montre alors que ce qui a déjà été vu ailleurs, et
        // un créateur sans audience n'en obtient jamais (R27).
        User auteur = TestUsers.active(users);
        publiee(auteur, VideoVisibility.PUBLIC, heures(6), 5000, 300, 100, null);
        Video neuve = publiee(auteur, VideoVisibility.PUBLIC, heures(0), 0, 0, 0, null);

        assertThat(ids(feeds.pourToi(spectateur.getId(), null, 20))).contains(neuve.getId());
        assertThat(scoreDe(neuve))
                .as("un score nul la reléguerait derrière tout le catalogue")
                .isGreaterThan(0);
    }

    @Test
    @DisplayName("La prime de fraîcheur s'efface avec le temps")
    void laFraicheurSEstompe() {
        // Sans quoi une vidéo que personne n'apprécie garderait éternellement son rang de
        // départ, et le fil se remplirait de contenus sans public.
        User auteur = TestUsers.active(users);
        Video ancienne = publiee(auteur, VideoVisibility.PUBLIC, heures(72), 0, 0, 0, null);
        Video neuve = publiee(auteur, VideoVisibility.PUBLIC, heures(0), 0, 0, 0, null);

        List<UUID> ordre = ids(feeds.pourToi(spectateur.getId(), null, 20));

        assertThat(ordre.indexOf(neuve.getId())).isLessThan(ordre.indexOf(ancienne.getId()));
    }

    @Test
    @DisplayName("Une vidéo déjà vue n'est plus proposée")
    void ecarteLesVideosDejaVues() {
        // Sans cette mémoire, un spectateur qui revient retrouve le même haut de
        // classement tant que les scores n'ont pas bougé.
        User auteur = TestUsers.active(users);
        Video vue = publiee(auteur, VideoVisibility.PUBLIC, heures(1), 500, 50, 20, null);
        Video pasVue = publiee(auteur, VideoVisibility.PUBLIC, heures(1), 10, 1, 0, null);

        FeedService avecMemoire = new FeedService(videos, renditionsPourFil, users, reglagesDuFil,
                memoireContenant(spectateur.getId(), vue.getId()));

        List<UUID> ordre = ids(avecMemoire.pourToi(spectateur.getId(), null, 20));

        assertThat(ordre).doesNotContain(vue.getId()).contains(pasVue.getId());
    }

    /** Une mémoire figée : le test n'a pas besoin de Redis pour vérifier le filtrage. */
    private static SeenVideos memoireContenant(UUID spectateur, UUID... videos) {
        java.util.Set<UUID> retenues = java.util.Set.of(videos);
        return new SeenVideos() {
            @Override public void marquer(UUID qui, java.util.Collection<UUID> lesquelles) {
            }

            @Override public java.util.Set<UUID> dejaVues(UUID qui) {
                return spectateur.equals(qui) ? retenues : java.util.Set.of();
            }
        };
    }

    @Test
    @DisplayName("Le fil des abonnements répond sur sa première page")
    void filAbonnementsPremierePage() {
        assertThat(feeds.abonnements(spectateur.getId(), null, null, 10).items()).isNotNull();
    }

    @Test
    @DisplayName("Le fil par hashtag répond sur sa première page")
    void filHashtagPremierePage() {
        assertThat(feeds.parHashtag("humour", null, null, 10).items()).isNotNull();
    }

    @Test
    @DisplayName("Le lot hors-ligne respecte le budget d'octets")
    void lotHorsLigneRespecteLeBudget() {
        User auteur = TestUsers.active(users);
        Video a = publiee(auteur, VideoVisibility.PUBLIC, heures(1), 100, 10, 5, null);
        Video b = publiee(auteur, VideoVisibility.PUBLIC, heures(2), 90, 9, 4, null);
        qualite(a, VideoQuality.Q240, 1_000_000L);
        qualite(b, VideoQuality.Q240, 1_000_000L);

        List<Video> lot = feeds.lotHorsLigne(spectateur.getId(), 1_500_000L);

        assertThat(lot).hasSize(1);
    }

    @Test
    @DisplayName("Une vidéo dont la taille est inconnue est écartée du lot hors-ligne")
    void ecarteLesTaillesInconnues() {
        // Sur une connexion facturée au mégaoctet, compter une taille inconnue pour zéro
        // ferait dépasser le budget sans prévenir.
        User auteur = TestUsers.active(users);
        publiee(auteur, VideoVisibility.PUBLIC, heures(1), 100, 10, 5, null);

        assertThat(feeds.lotHorsLigne(spectateur.getId(), 10_000_000L)).isEmpty();
    }

    // ------------------------------------------------------------------

    private static List<UUID> ids(FeedService.Page page) {
        return page.items().stream().map(Video::getId).toList();
    }

    private static Instant heures(int h) {
        return Instant.now().minus(h, ChronoUnit.HOURS);
    }

    private City ville(String nom) {
        return cities.findByCountryCodeOrderByNameAsc("BF").stream()
                .filter(c -> c.getName().equals(nom))
                .findFirst()
                .orElseGet(() -> {
                    City c = new City();
                    c.setName(nom);
                    c.setCountryCode("BF");
                    return cities.save(c);
                });
    }

    private Video publiee(User auteur, VideoVisibility visibilite, Instant publiee,
                          long vues, int likes, int partages, City ville) {
        Video v = new Video();
        v.setAuthor(auteur);
        v.setOriginalKey("uploads/" + auteur.getId() + "/video/" + UUID.randomUUID());
        v.setStatus(VideoStatus.PUBLISHED);
        v.setVisibility(visibilite);
        v.setPublishedAt(publiee);
        v.setViewCount(vues);
        v.setLikeCount(likes);
        v.setShareCount(partages);
        v.setCity(ville);
        Video enregistree = videos.save(v);
        // Le fil lit un score matérialisé, écrit par le job : sans ce recalcul, toutes
        // les vidéos resteraient à zéro et le classement ne voudrait rien dire.
        scores.recalculer();
        return enregistree;
    }

    private void qualite(Video video, VideoQuality qualite, Long taille) {
        VideoRendition r = new VideoRendition();
        r.setId(new VideoRenditionId(video.getId(), qualite));
        r.setPlaylistKey("videos/" + video.getId() + "/" + qualite.name().toLowerCase() + ".m3u8");
        r.setBitrateKbps(400);
        r.setSizeBytes(taille);
        renditions.save(r);
    }
}
