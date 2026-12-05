package com.rakire.service;

import com.rakire.domain.enums.VideoStatus;
import com.rakire.domain.enums.VideoVisibility;
import com.rakire.domain.user.User;
import com.rakire.domain.video.Video;
import com.rakire.graphql.Cursors;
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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pagination des vidéos d'un profil.
 *
 * <p>Classe distincte de la visibilité : deux sujets, deux endroits où chercher quand l'un
 * casse.
 */
@SpringBootTest
@Import(PostgresTestcontainer.class)
class ProfileVideoPaginationTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @Autowired
    ProfileVideoService profils;

    @Autowired
    VideoRepository videos;

    @Autowired
    UserRepository users;

    private User auteur;

    @BeforeEach
    void setUp() {
        auteur = TestUsers.active(users);
    }

    @Test
    @DisplayName("Les pages se suivent sans doublon ni trou")
    void paginationCoherente() {
        List<UUID> attendues = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            attendues.add(video().getId());
        }

        List<UUID> parcourues = new ArrayList<>();
        String curseur = null;
        for (int page = 0; page < 5; page++) {
            ProfileVideoService.Page resultat = lire(curseur, 3);
            parcourues.addAll(resultat.items().stream().map(Video::getId).toList());
            curseur = resultat.nextCursor();
            if (curseur == null) {
                break;
            }
        }

        assertThat(parcourues)
                .as("aucune vidéo vue deux fois")
                .doesNotHaveDuplicates();
        assertThat(parcourues)
                .as("toutes les vidéos du profil ont été parcourues")
                .containsExactlyInAnyOrderElementsOf(attendues);
    }

    @Test
    @DisplayName("La dernière page ne propose pas de curseur")
    void finDeListe() {
        video();
        video();

        ProfileVideoService.Page page = lire(null, 20);

        assertThat(page.hasMore()).isFalse();
        assertThat(page.nextCursor()).isNull();
    }

    @Test
    @DisplayName("Une page pleine annonce qu'il reste quelque chose")
    void pageSuivanteAnnoncee() {
        video();
        video();
        video();

        ProfileVideoService.Page page = lire(null, 2);

        assertThat(page.items()).hasSize(2);
        assertThat(page.hasMore()).isTrue();
        assertThat(page.nextCursor()).isNotNull();
    }

    @Test
    @DisplayName("L'auteur est lisible hors transaction")
    void auteurUtilisableApresLaTransaction() {
        // Le point du test : open-in-view est désactivé, et GraphQL lit author.username
        // bien après la fermeture de la transaction. Sans join fetch, chaque vidéo d'un
        // profil échouait sur une LazyInitializationException, et la grille restait vide.
        video();

        List<Video> videos = lire(null, 20).items();

        assertThat(videos).isNotEmpty();
        assertThat(videos.get(0).getAuthor().getUsername())
                .as("l'auteur doit être chargé par la requête, pas par un proxy")
                .isEqualTo(auteur.getUsername());
    }

    @Test
    @DisplayName("Un profil sans vidéo rend une page vide, pas une erreur")
    void profilVide() {
        ProfileVideoService.Page page = lire(null, 20);

        assertThat(page.items()).isEmpty();
        assertThat(page.hasMore()).isFalse();
        assertThat(page.nextCursor()).isNull();
    }

    @Test
    @DisplayName("Les vidéos sont rendues de la plus récente à la plus ancienne")
    void ordreAntichronologique() {
        Video ancienne = video();
        Video recente = video();

        List<UUID> ordre = lire(null, 20).items().stream().map(Video::getId).toList();

        assertThat(ordre.indexOf(recente.getId()))
                .isLessThan(ordre.indexOf(ancienne.getId()));
    }

    // ------------------------------------------------------------------

    /** Lit une page comme le fait le contrôleur, curseur encodé compris. */
    private ProfileVideoService.Page lire(String curseur, int taille) {
        Instant date = null;
        UUID id = null;
        if (curseur != null) {
            String[] parties = Cursors.decode(curseur, 2);
            date = Instant.parse(parties[0]);
            id = UUID.fromString(parties[1]);
        }
        return profils.duProfil(auteur.getId(), auteur.getId(), date, id, taille);
    }

    private Video video() {
        Video v = new Video();
        v.setAuthor(auteur);
        v.setOriginalKey("uploads/" + auteur.getId() + "/video/" + UUID.randomUUID());
        v.setStatus(VideoStatus.PUBLISHED);
        v.setVisibility(VideoVisibility.PUBLIC);
        return videos.saveAndFlush(v);
    }
}
