package com.rakire.service;

import com.rakire.domain.enums.ContentStatus;
import com.rakire.domain.enums.VideoStatus;
import com.rakire.domain.enums.VideoVisibility;
import com.rakire.domain.user.User;
import com.rakire.domain.video.Comment;
import com.rakire.domain.video.Video;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.CommentRepository;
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

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Interactions contre une vraie base : l'idempotence des likes repose sur des clés
 * primaires et des {@code ON CONFLICT}, qu'une doublure ne reproduirait pas.
 */
@SpringBootTest
@Import(PostgresTestcontainer.class)
class InteractionServiceTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @Autowired
    InteractionService interactions;

    @Autowired
    UserRepository users;

    @Autowired
    VideoRepository videos;

    @Autowired
    CommentRepository comments;

    private User auteur;
    private Video video;

    @BeforeEach
    void setUp() {
        auteur = TestUsers.active(users);
        video = publiee(auteur, VideoVisibility.PUBLIC);
    }

    @Test
    @DisplayName("Aimer deux fois ne compte qu'un like")
    void likeIdempotent() {
        User spectateur = TestUsers.active(users);

        interactions.like(spectateur.getId(), video.getId());
        Video apres = interactions.like(spectateur.getId(), video.getId());

        assertThat(apres.getLikeCount())
                .as("un double appui, banal sur une connexion lente, ne doit pas compter deux fois")
                .isEqualTo(1);
    }

    @Test
    @DisplayName("Retirer son like deux fois ne rend pas le compteur négatif")
    void unlikeIdempotent() {
        User spectateur = TestUsers.active(users);
        interactions.like(spectateur.getId(), video.getId());

        interactions.unlike(spectateur.getId(), video.getId());
        Video apres = interactions.unlike(spectateur.getId(), video.getId());

        assertThat(apres.getLikeCount()).isZero();
    }

    @Test
    @DisplayName("La mutation renvoie le compteur à jour")
    void renvoieLeCompteurAJour() {
        // Un UPDATE en JPQL ne rafraîchit pas les entités déjà chargées en session.
        User spectateur = TestUsers.active(users);

        assertThat(interactions.like(spectateur.getId(), video.getId()).getLikeCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("Commenter incrémente le compteur de la vidéo")
    void commenter() {
        User lecteur = TestUsers.active(users);

        Comment commentaire = interactions.addComment(lecteur.getId(), video.getId(), "Trop fort !", null);

        assertThat(commentaire.getContent()).isEqualTo("Trop fort !");
        assertThat(videos.findById(video.getId()).orElseThrow().getCommentCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("Une réponse à une réponse se rattache au commentaire racine")
    void deuxNiveauxSeulement() {
        // Au-delà de deux niveaux, un fil devient illisible sur un écran de téléphone.
        User lecteur = TestUsers.active(users);
        Comment racine = interactions.addComment(lecteur.getId(), video.getId(), "Racine", null);
        Comment reponse = interactions.addComment(lecteur.getId(), video.getId(), "Reponse", racine.getId());

        Comment sousReponse = interactions.addComment(
                lecteur.getId(), video.getId(), "Sous-reponse", reponse.getId());

        assertThat(sousReponse.getParent().getId()).isEqualTo(racine.getId());
    }

    @Test
    @DisplayName("Supprimer un commentaire le masque sans effacer la ligne")
    void suppressionLogique() {
        User lecteur = TestUsers.active(users);
        Comment commentaire = interactions.addComment(lecteur.getId(), video.getId(), "A retirer", null);

        interactions.deleteComment(lecteur.getId(), commentaire.getId());

        Comment relu = comments.findById(commentaire.getId()).orElseThrow();
        assertThat(relu.getStatus()).isEqualTo(ContentStatus.HIDDEN);
        assertThat(videos.findById(video.getId()).orElseThrow().getCommentCount()).isZero();
    }

    @Test
    @DisplayName("Supprimer deux fois ne décrémente pas deux fois")
    void suppressionIdempotente() {
        User lecteur = TestUsers.active(users);
        Comment commentaire = interactions.addComment(lecteur.getId(), video.getId(), "A retirer", null);

        interactions.deleteComment(lecteur.getId(), commentaire.getId());
        interactions.deleteComment(lecteur.getId(), commentaire.getId());

        assertThat(videos.findById(video.getId()).orElseThrow().getCommentCount()).isZero();
    }

    @Test
    @DisplayName("L'auteur de la vidéo peut retirer un commentaire qu'elle a reçu")
    void auteurModereSesCommentaires() {
        User lecteur = TestUsers.active(users);
        Comment commentaire = interactions.addComment(lecteur.getId(), video.getId(), "Bof", null);

        assertThat(interactions.deleteComment(auteur.getId(), commentaire.getId())).isTrue();
    }

    @Test
    @DisplayName("Un tiers ne peut pas retirer le commentaire d'autrui")
    void tiersNePeutPasSupprimer() {
        User lecteur = TestUsers.active(users);
        User tiers = TestUsers.active(users);
        Comment commentaire = interactions.addComment(lecteur.getId(), video.getId(), "A moi", null);

        assertThatThrownBy(() -> interactions.deleteComment(tiers.getId(), commentaire.getId()))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .as("même code qu'un commentaire inexistant")
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    @DisplayName("Aimer un commentaire deux fois ne compte qu'une fois")
    void likeCommentaireIdempotent() {
        // V1 n'avait aucune table pour ces likes : sans elle, le compteur aurait monté
        // à chaque appui.
        User lecteur = TestUsers.active(users);
        Comment commentaire = interactions.addComment(lecteur.getId(), video.getId(), "Bien vu", null);

        interactions.likeComment(lecteur.getId(), commentaire.getId());
        Comment apres = interactions.likeComment(lecteur.getId(), commentaire.getId());

        assertThat(apres.getLikeCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("Partager compte chaque partage et renvoie un lien")
    void partager() {
        // Non idempotent à dessein : partager deux fois, c'est bien deux partages.
        User lecteur = TestUsers.active(users);

        String lien = interactions.share(lecteur.getId(), video.getId(), "https://exemple.test");
        interactions.share(lecteur.getId(), video.getId(), "https://exemple.test");

        assertThat(lien).contains(video.getId().toString());
        assertThat(videos.findById(video.getId()).orElseThrow().getShareCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("Une vidéo privée n'est pas aimable par un tiers")
    void videoPriveeInaccessible() {
        Video privee = publiee(auteur, VideoVisibility.PRIVATE);
        User tiers = TestUsers.active(users);

        assertThatThrownBy(() -> interactions.like(tiers.getId(), privee.getId()))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    private Video publiee(User auteur, VideoVisibility visibilite) {
        Video v = new Video();
        v.setAuthor(auteur);
        v.setOriginalKey("uploads/" + auteur.getId() + "/video/" + UUID.randomUUID());
        v.setStatus(VideoStatus.PUBLISHED);
        v.setVisibility(visibilite);
        return videos.save(v);
    }
}
