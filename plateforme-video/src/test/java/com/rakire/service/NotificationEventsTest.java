package com.rakire.service;

import com.rakire.domain.enums.NotificationType;
import com.rakire.domain.enums.VideoStatus;
import com.rakire.domain.enums.VideoVisibility;
import com.rakire.domain.notification.Notification;
import com.rakire.domain.user.User;
import com.rakire.domain.video.Comment;
import com.rakire.domain.video.Video;
import com.rakire.repository.UserRepository;
import com.rakire.repository.VideoRepository;
import com.rakire.support.PostgresTestcontainer;
import com.rakire.support.TestSecrets;
import com.rakire.support.TestUsers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Les notifications produites par les actions existantes.
 *
 * <p>Le tuyau temps réel était en place depuis l'étape WebSocket, mais rien ne l'alimentait :
 * c'est ce branchement que ces cas vérifient.
 */
@SpringBootTest
@Import(PostgresTestcontainer.class)
class NotificationEventsTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @Autowired
    UserService utilisateurs;

    @Autowired
    InteractionService interactions;

    @Autowired
    NotificationService notifications;

    @Autowired
    UserRepository users;

    @Autowired
    VideoRepository videos;

    @Test
    @DisplayName("S'abonner prévient la personne suivie")
    void abonnementNotifie() {
        User suivi = TestUsers.active(users);
        User abonne = TestUsers.active(users);

        utilisateurs.follow(abonne.getId(), suivi.getId());

        assertThat(typesRecus(suivi)).containsExactly(NotificationType.NEW_FOLLOWER);
    }

    @Test
    @DisplayName("Se réabonner ne prévient pas une seconde fois")
    void abonnementIdempotent() {
        // Un double appui est banal sur une connexion lente : il ne doit pas produire
        // deux notifications identiques.
        User suivi = TestUsers.active(users);
        User abonne = TestUsers.active(users);

        utilisateurs.follow(abonne.getId(), suivi.getId());
        utilisateurs.follow(abonne.getId(), suivi.getId());

        assertThat(typesRecus(suivi)).hasSize(1);
    }

    @Test
    @DisplayName("Aimer une vidéo prévient son auteur")
    void likeNotifie() {
        User auteur = TestUsers.active(users);
        Video video = publiee(auteur);
        User spectateur = TestUsers.active(users);

        interactions.like(spectateur.getId(), video.getId());

        assertThat(typesRecus(auteur)).containsExactly(NotificationType.LIKE);
    }

    @Test
    @DisplayName("Ré-aimer après avoir retiré son like ne prévient pas une seconde fois")
    void likeRepeteNePrevientPasDeNouveau() {
        User auteur = TestUsers.active(users);
        Video video = publiee(auteur);
        User spectateur = TestUsers.active(users);

        interactions.like(spectateur.getId(), video.getId());
        interactions.unlike(spectateur.getId(), video.getId());
        interactions.like(spectateur.getId(), video.getId());

        // R28 corrigé : ré-aimer créait une nouvelle notification à chaque tour, et basculer
        // le like en boucle inondait la boîte d'un créateur. Une seule suffit.
        assertThat(typesRecus(auteur)).containsExactly(NotificationType.LIKE);
    }

    @Test
    @DisplayName("Commenter prévient l'auteur de la vidéo")
    void commentaireNotifie() {
        User auteur = TestUsers.active(users);
        Video video = publiee(auteur);
        User lecteur = TestUsers.active(users);

        interactions.addComment(lecteur.getId(), video.getId(), "Trop fort !", null);

        assertThat(typesRecus(auteur)).containsExactly(NotificationType.COMMENT);
    }

    @Test
    @DisplayName("Répondre prévient l'auteur du commentaire, pas seulement celui de la vidéo")
    void reponseNotifieLesDeux() {
        User auteurVideo = TestUsers.active(users);
        Video video = publiee(auteurVideo);
        User commentateur = TestUsers.active(users);
        User repondeur = TestUsers.active(users);
        Comment racine = interactions.addComment(commentateur.getId(), video.getId(), "Racine", null);

        interactions.addComment(repondeur.getId(), video.getId(), "Ma réponse", racine.getId());

        assertThat(typesRecus(commentateur)).contains(NotificationType.REPLY);
        assertThat(typesRecus(auteurVideo)).contains(NotificationType.COMMENT);
    }

    @Test
    @DisplayName("Une seule notification quand l'auteur de la vidéo est aussi celui du commentaire")
    void pasDeDoublon() {
        // Sinon il recevrait le même événement deux fois à quelques millisecondes d'écart.
        User auteur = TestUsers.active(users);
        Video video = publiee(auteur);
        Comment sien = interactions.addComment(auteur.getId(), video.getId(), "Mon commentaire", null);
        User repondeur = TestUsers.active(users);

        interactions.addComment(repondeur.getId(), video.getId(), "Ma réponse", sien.getId());

        assertThat(typesRecus(auteur)).containsExactly(NotificationType.REPLY);
    }

    // ------------------------------------------------------------------

    private List<NotificationType> typesRecus(User destinataire) {
        return notifications.page(destinataire.getId(), null, null, 50).items()
                .stream().map(Notification::getType).toList();
    }

    private Video publiee(User auteur) {
        Video v = new Video();
        v.setAuthor(auteur);
        v.setOriginalKey("uploads/" + auteur.getId() + "/video/" + UUID.randomUUID());
        v.setStatus(VideoStatus.PUBLISHED);
        v.setVisibility(VideoVisibility.PUBLIC);
        return videos.save(v);
    }
}
