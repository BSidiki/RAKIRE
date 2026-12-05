package com.rakire.service;

import com.rakire.domain.enums.VideoStatus;
import com.rakire.domain.enums.VideoVisibility;
import com.rakire.domain.sound.Sound;
import com.rakire.domain.user.User;
import com.rakire.domain.video.Video;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.UserRepository;
import com.rakire.repository.VideoHashtagRepository;
import com.rakire.storage.ObjectStorage;
import com.rakire.storage.UploadService;
import com.rakire.storage.UploadUsage;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

/**
 * Cycle de vie de la vidéo. Le stockage est simulé : ce qu'on vérifie ici, ce sont les règles
 * métier — statut initial, visibilité, hashtags, appartenance — pas le protocole S3, déjà
 * couvert par {@code UploadFlowTest} contre un vrai serveur.
 */
@SpringBootTest
@Import(PostgresTestcontainer.class)
class VideoServiceTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @MockitoBean
    UploadService uploads;

    @Autowired
    VideoService videos;

    @Autowired
    UserRepository users;

    @Autowired
    VideoHashtagRepository videoHashtags;

    @Autowired
    com.rakire.repository.SoundRepository sounds;

    private User auteur;

    @BeforeEach
    void setUp() {
        auteur = TestUsers.active(users);
        when(uploads.verifyOwnedObject(any(), any(), any()))
                .thenReturn(new ObjectStorage.ObjectInfo("cle", 1000, "video/mp4", Instant.now()));
    }

    @Test
    @DisplayName("Une vidéo naît en cours de traitement, jamais publiée d'emblée")
    void naitEnTraitement() {
        // Rien ne doit être visible avant que le transcodage ait produit les qualités :
        // publier tout de suite exposerait un fichier brut non validé.
        Video video = creer("Mon premier post", VideoVisibility.PUBLIC, null);

        assertThat(video.getStatus()).isEqualTo(VideoStatus.PROCESSING);
        assertThat(video.getPublishedAt()).isNull();
    }

    @Test
    @DisplayName("La clé envoyée est vérifiée avant toute création")
    void verifieLaCle() {
        doThrow(new ApiException(ErrorCode.OBJECT_NOT_FOUND, "Fichier introuvable, renvoyez-le"))
                .when(uploads).verifyOwnedObject(eq(auteur.getId()), eq(UploadUsage.VIDEO), any());

        assertThatThrownBy(() -> creer("Legende", VideoVisibility.PUBLIC, null))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.OBJECT_NOT_FOUND);
    }

    @Test
    @DisplayName("Les hashtags de la légende sont extraits et normalisés")
    void extraitLesHashtags() {
        Video video = creer("Soiree a #Ouaga avec #RAKIRE et #ouaga", VideoVisibility.PUBLIC, null);

        List<Object[]> tags = videoHashtags.findTagsFor(List.of(video.getId()));

        // #Ouaga et #ouaga sont le même sujet : deux entrées fausseraient les tendances.
        assertThat(tags).extracting(ligne -> (String) ligne[1])
                .containsExactlyInAnyOrder("ouaga", "rakire");
    }

    @Test
    @DisplayName("Une liste explicite de hashtags l'emporte sur la légende")
    void listeExpliciteprioritaire() {
        Video video = creer("Texte avec #ignore", VideoVisibility.PUBLIC, List.of("#Danse", "musique"));

        assertThat(videoHashtags.findTagsFor(List.of(video.getId())))
                .extracting(ligne -> (String) ligne[1])
                .containsExactlyInAnyOrder("danse", "musique");
    }

    @Test
    @DisplayName("Une vidéo privée n'est lisible que par son auteur")
    void videoPriveeReserveeALAuteur() {
        Video video = creer("Privee", VideoVisibility.PRIVATE, null);
        video.setStatus(VideoStatus.PUBLISHED);

        User autre = TestUsers.active(users);

        assertThat(videos.estLisible(video, auteur.getId())).isTrue();
        assertThat(videos.estLisible(video, autre.getId())).isFalse();
        assertThat(videos.estLisible(video, null)).as("visiteur anonyme").isFalse();
    }

    @Test
    @DisplayName("Une vidéo en cours de traitement n'est pas encore lisible par les autres")
    void videoEnTraitementInvisible() {
        Video video = creer("En cours", VideoVisibility.PUBLIC, null);

        assertThat(videos.estLisible(video, auteur.getId())).as("son auteur la voit").isTrue();
        assertThat(videos.estLisible(video, UUID.randomUUID())).isFalse();
    }

    @Test
    @DisplayName("On ne modifie pas la vidéo de quelqu'un d'autre")
    void modificationReserveeALAuteur() {
        Video video = creer("A moi", VideoVisibility.PUBLIC, null);
        User autre = TestUsers.active(users);

        assertThatThrownBy(() -> videos.update(autre.getId(), video.getId(), "detourne", null, null))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .as("même code qu'une vidéo inexistante : ne pas confirmer qu'elle existe")
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    @DisplayName("Supprimer marque la vidéo retirée sans effacer la ligne")
    void suppressionLogique() {
        // Signalements, cadeaux et grand livre référencent la vidéo ; le grand livre est en
        // ajout seul, une suppression physique casserait ces liens.
        Video video = creer("A retirer", VideoVisibility.PUBLIC, null);

        videos.delete(auteur.getId(), video.getId());

        assertThat(videos.lisiblePar(auteur.getId(), video.getId())).isNotNull();
        assertThat(videos.lisiblePar(UUID.randomUUID(), video.getId())).isNull();
    }

    @Test
    @DisplayName("Une réponse exige à la fois la vidéo d'origine et son type")
    void remixIncomplet() {
        assertThatThrownBy(() -> videos.create(auteur.getId(), "uploads/x/video/y", "Reponse",
                VideoVisibility.PUBLIC, null, null, null, UUID.randomUUID(), null, null, null))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.VALIDATION);
    }

    @Test
    @DisplayName("Retirer une vidéo décompte la reprise de son son")
    void suppressionDecompteLeSon() {
        // Le compteur classe les tendances : sans ce décompte, un son resterait en tête
        // grâce à des vidéos qui n'existent plus.
        Sound son = sonDeTest();
        Video video = videos.create(auteur.getId(),
                "uploads/" + auteur.getId() + "/video/" + UUID.randomUUID(),
                null, VideoVisibility.PUBLIC, null, son.getId(), 0, null, null, null, null);
        assertThat(sounds.findById(son.getId()).orElseThrow().getUseCount()).isEqualTo(1);

        videos.delete(auteur.getId(), video.getId());

        assertThat(sounds.findById(son.getId()).orElseThrow().getUseCount()).isZero();
    }

    @Test
    @DisplayName("Retirer deux fois ne décompte qu'une reprise")
    void suppressionIdempotente() {
        Sound son = sonDeTest();
        Video video = videos.create(auteur.getId(),
                "uploads/" + auteur.getId() + "/video/" + UUID.randomUUID(),
                null, VideoVisibility.PUBLIC, null, son.getId(), 0, null, null, null, null);

        videos.delete(auteur.getId(), video.getId());
        videos.delete(auteur.getId(), video.getId());

        assertThat(sounds.findById(son.getId()).orElseThrow().getUseCount()).isZero();
    }

    private Sound sonDeTest() {
        Sound son = new Sound();
        son.setOwner(auteur);
        son.setTitle("Son de test");
        son.setAudioKey("videos/" + UUID.randomUUID() + "/son.m4a");
        son.setDurationMs(15_000);
        son.setUseCount(0);
        return sounds.save(son);
    }

    private Video creer(String caption, VideoVisibility visibility, List<String> hashtags) {
        return videos.create(auteur.getId(), "uploads/" + auteur.getId() + "/video/" + UUID.randomUUID(),
                caption, visibility, null, null, null, null, null, null, hashtags);
    }
}
