package com.rakire.service;

import com.rakire.domain.enums.NotificationType;
import com.rakire.domain.notification.Notification;
import com.rakire.domain.user.User;
import com.rakire.domain.video.Video;
import com.rakire.repository.NotificationRepository;
import com.rakire.repository.UserRepository;
import com.rakire.support.PostgresTestcontainer;
import com.rakire.support.RakireFixtures;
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

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * R28 : aimer et retirer en boucle ne doit plus inonder la boîte d'un créateur, et les
 * likes d'une même vidéo se regroupent.
 */
@SpringBootTest
@Import({PostgresTestcontainer.class, RakireFixtures.class})
class LikeNotificationGroupingTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @Autowired
    InteractionService interactions;

    @Autowired
    NotificationService notificationsService;

    @Autowired
    NotificationTexts textes;

    @Autowired
    NotificationRepository notifications;

    @Autowired
    UserRepository users;

    @Autowired
    RakireFixtures fixtures;

    private User createur;
    private Video video;

    @BeforeEach
    void setUp() {
        createur = TestUsers.active(users);
        video = fixtures.videoPublique(createur);
    }

    @Test
    @DisplayName("Aimer et retirer en boucle ne produit qu'une notification")
    void enBoucle() {
        User taquin = TestUsers.active(users);
        for (int i = 0; i < 6; i++) {
            interactions.like(taquin.getId(), video.getId());
            interactions.unlike(taquin.getId(), video.getId());
        }
        assertThat(likes()).hasSize(1);
    }

    @Test
    @DisplayName("Plusieurs personnes : une seule notification, qui les compte")
    void regroupement() {
        User awa = TestUsers.active(users);
        User kouka = TestUsers.active(users);
        User jeneba = TestUsers.active(users);
        interactions.like(awa.getId(), video.getId());
        interactions.like(kouka.getId(), video.getId());
        interactions.unlike(kouka.getId(), video.getId());
        interactions.like(kouka.getId(), video.getId()); // Kouka ne compte qu'une fois
        interactions.like(jeneba.getId(), video.getId());

        List<Notification> groupe = likes();
        assertThat(groupe).hasSize(1);
        Notification n = groupe.getFirst();
        assertThat(n.getActorId()).as("le dernier à avoir aimé est nommé").isEqualTo(jeneba.getId());
        assertThat(textes.rediger(n, "Jeneba", "fr"))
                .isEqualTo("Jeneba et 2 autres personnes ont aimé votre vidéo");
    }

    @Test
    @DisplayName("Seul, le texte reste celui d'un like simple ; à deux, « 1 autre personne »")
    void textes() {
        User awa = TestUsers.active(users);
        interactions.like(awa.getId(), video.getId());
        assertThat(textes.rediger(likes().getFirst(), "Awa", "fr"))
                .isEqualTo("Awa a aimé votre vidéo");

        interactions.like(TestUsers.active(users).getId(), video.getId());
        assertThat(textes.rediger(likes().getFirst(), "Kouka", "fr"))
                .isEqualTo("Kouka et 1 autre personne ont aimé votre vidéo");
    }

    @Test
    @DisplayName("Une fois lue, un nouveau like crée une nouvelle notification")
    void apresLecture() {
        interactions.like(TestUsers.active(users).getId(), video.getId());
        notificationsService.toutMarquerLu(createur.getId());

        interactions.like(TestUsers.active(users).getId(), video.getId());

        assertThat(likes()).hasSize(2);
    }

    @Test
    @DisplayName("Même lue, la même personne ne relance pas la notification avant 24 heures")
    void memePersonneApresLecture() {
        User taquin = TestUsers.active(users);
        interactions.like(taquin.getId(), video.getId());
        notificationsService.toutMarquerLu(createur.getId());

        interactions.unlike(taquin.getId(), video.getId());
        interactions.like(taquin.getId(), video.getId());

        assertThat(likes()).hasSize(1);
    }

    private List<Notification> likes() {
        return notifications.findAll().stream()
                .filter(n -> n.getRecipientId().equals(createur.getId()))
                .filter(n -> n.getType() == NotificationType.LIKE)
                .toList();
    }
}
