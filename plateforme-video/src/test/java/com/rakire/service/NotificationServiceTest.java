package com.rakire.service;

import com.rakire.domain.enums.DevicePlatform;
import com.rakire.domain.enums.NotificationType;
import com.rakire.domain.enums.TargetType;
import com.rakire.domain.notification.Notification;
import com.rakire.domain.user.User;
import com.rakire.repository.DeviceTokenRepository;
import com.rakire.repository.NotificationRepository;
import com.rakire.repository.UserRepository;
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
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Création, réglages et pagination des notifications. */
@SpringBootTest
@Import(PostgresTestcontainer.class)
class NotificationServiceTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @Autowired
    NotificationService notifications;

    @Autowired
    NotificationRepository depot;

    @Autowired
    DeviceTokenRepository appareils;

    @Autowired
    UserRepository users;

    @Test
    @DisplayName("Une notification est enregistrée pour son destinataire")
    void enregistre() {
        User destinataire = TestUsers.active(users);
        User acteur = TestUsers.active(users);

        notifications.notifier(destinataire.getId(), acteur.getId(),
                NotificationType.NEW_FOLLOWER, TargetType.USER, acteur.getId(), null);

        assertThat(mesNotifications(destinataire))
                .singleElement()
                .satisfies(n -> {
                    assertThat(n.getType()).isEqualTo(NotificationType.NEW_FOLLOWER);
                    assertThat(n.getActorId()).isEqualTo(acteur.getId());
                    assertThat(n.getReadAt()).isNull();
                });
    }

    @Test
    @DisplayName("On ne se notifie pas soi-même")
    void pasDeNotificationDeSoi() {
        // Aimer sa propre vidéo ou répondre à son propre commentaire est courant ; ce
        // serait un bruit permanent dans sa propre boîte.
        User moi = TestUsers.active(users);

        notifications.notifier(moi.getId(), moi.getId(),
                NotificationType.LIKE, TargetType.VIDEO, UUID.randomUUID(), null);

        assertThat(mesNotifications(moi)).isEmpty();
    }

    @Test
    @DisplayName("Une catégorie désactivée ne produit aucune notification")
    void respecteLesPreferences() {
        User destinataire = TestUsers.active(users);
        User acteur = TestUsers.active(users);
        notifications.reglerPreference(destinataire.getId(), NotificationType.LIKE, false, false);

        notifications.notifier(destinataire.getId(), acteur.getId(),
                NotificationType.LIKE, TargetType.VIDEO, UUID.randomUUID(), null);

        assertThat(mesNotifications(destinataire)).isEmpty();
    }

    @Test
    @DisplayName("Sans réglage enregistré, la catégorie est acceptée")
    void accepteParDefaut() {
        // Les préférences ne sont écrites que lorsque l'utilisateur en change une :
        // l'absence de ligne ne doit pas valoir refus, sinon personne ne recevrait rien.
        User destinataire = TestUsers.active(users);
        User acteur = TestUsers.active(users);

        notifications.notifier(destinataire.getId(), acteur.getId(),
                NotificationType.GIFT, TargetType.VIDEO, UUID.randomUUID(), null);

        assertThat(mesNotifications(destinataire)).hasSize(1);
    }

    @Test
    @DisplayName("Tout marquer lu ne compte que ce qui ne l'était pas")
    void marquerLu() {
        User destinataire = TestUsers.active(users);
        User acteur = TestUsers.active(users);
        notifier(destinataire, acteur, 3);

        assertThat(notifications.toutMarquerLu(destinataire.getId())).isEqualTo(3);
        assertThat(notifications.toutMarquerLu(destinataire.getId()))
                .as("un second appel ne doit rien remarquer")
                .isZero();
    }

    @Test
    @DisplayName("La pagination ne renvoie pas deux fois la même notification")
    void paginationCoherente() {
        User destinataire = TestUsers.active(users);
        User acteur = TestUsers.active(users);
        notifier(destinataire, acteur, 5);

        NotificationService.Page premiere = notifications.page(destinataire.getId(), null, null, 2);
        assertThat(premiere.hasMore()).isTrue();

        String[] parties = com.rakire.graphql.Cursors.decode(premiere.nextCursor(), 2);
        NotificationService.Page seconde = notifications.page(destinataire.getId(),
                java.time.Instant.parse(parties[0]), Long.valueOf(parties[1]), 2);

        assertThat(ids(seconde)).doesNotContainAnyElementsOf(ids(premiere));
    }

    @Test
    @DisplayName("Un jeton d'appareil qui change de compte est réaffecté")
    void jetonReaffecte() {
        // Téléphone partagé ou revendu : le même jeton revient avec un autre compte. Une
        // insertion échouerait sur la contrainte d'unicité, donc à la connexion.
        User premier = TestUsers.active(users);
        User second = TestUsers.active(users);
        String jeton = "jeton-" + UUID.randomUUID();

        notifications.enregistrerAppareil(premier.getId(), jeton, DevicePlatform.ANDROID);
        notifications.enregistrerAppareil(second.getId(), jeton, DevicePlatform.ANDROID);

        assertThat(appareils.findByToken(jeton)).get()
                .extracting(a -> a.getUserId())
                .isEqualTo(second.getId());
    }

    @Test
    @DisplayName("Un tiers ne peut pas supprimer le jeton de quelqu'un d'autre")
    void jetonProtege() {
        // Sans cette vérification, connaître un jeton suffirait à couper les
        // notifications de son propriétaire.
        User proprietaire = TestUsers.active(users);
        User tiers = TestUsers.active(users);
        String jeton = "jeton-" + UUID.randomUUID();
        notifications.enregistrerAppareil(proprietaire.getId(), jeton, DevicePlatform.ANDROID);

        assertThat(notifications.oublierAppareil(tiers.getId(), jeton)).isFalse();
        assertThat(appareils.findByToken(jeton)).isPresent();
    }

    // ------------------------------------------------------------------

    private void notifier(User destinataire, User acteur, int combien) {
        for (int i = 0; i < combien; i++) {
            notifications.notifier(destinataire.getId(), acteur.getId(), NotificationType.SYSTEM,
                    null, null, Map.of("extrait", "message " + i));
        }
    }

    private List<Notification> mesNotifications(User destinataire) {
        return notifications.page(destinataire.getId(), null, null, 50).items();
    }

    private static List<Long> ids(NotificationService.Page page) {
        return page.items().stream().map(Notification::getId).toList();
    }
}
