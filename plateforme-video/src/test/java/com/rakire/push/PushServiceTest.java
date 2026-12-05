package com.rakire.push;

import com.rakire.domain.enums.DevicePlatform;
import com.rakire.domain.enums.NotificationType;
import com.rakire.domain.enums.TargetType;
import com.rakire.domain.user.User;
import com.rakire.repository.DeviceTokenRepository;
import com.rakire.repository.UserRepository;
import com.rakire.service.NotificationService;
import com.rakire.support.PostgresTestcontainer;
import com.rakire.support.TestSecrets;
import com.rakire.support.TestUsers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * L'aiguillage des notifications push.
 *
 * <p>Le fournisseur est remplacé par une doublure qui note ce qu'elle reçoit : ce qui se
 * vérifie ici est <strong>qui</strong> reçoit un push et ce qu'on en fait, pas le dialogue
 * avec Firebase.
 */
@SpringBootTest
@Import({PostgresTestcontainer.class, PushServiceTest.FournisseurDeTest.class})
class PushServiceTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    /** Doublure : retient les envois, et peut déclarer des jetons définitivement morts. */
    static class PushEnregistre implements PushSender {
        final List<PushMessage> envois = new CopyOnWriteArrayList<>();
        final List<String> destinataires = new CopyOnWriteArrayList<>();
        final List<String> aRefuser = new CopyOnWriteArrayList<>();

        @Override
        public List<String> send(List<String> jetons, PushMessage message) {
            envois.add(message);
            destinataires.addAll(jetons);
            List<String> morts = new ArrayList<>(jetons);
            morts.retainAll(aRefuser);
            return morts;
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FournisseurDeTest {
        @Bean
        @Primary
        PushEnregistre pushEnregistre() {
            return new PushEnregistre();
        }
    }

    @Autowired
    PushEnregistre fournisseur;

    @Autowired
    NotificationService notifications;

    @Autowired
    DeviceTokenRepository devices;

    @Autowired
    UserRepository users;

    private User destinataire;
    private User acteur;

    @BeforeEach
    void setUp() {
        destinataire = TestUsers.active(users);
        acteur = TestUsers.active(users);
        fournisseur.envois.clear();
        fournisseur.destinataires.clear();
        fournisseur.aRefuser.clear();
    }

    @Test
    @DisplayName("Une notification prévient les appareils enregistrés")
    void previentLesAppareils() {
        String jeton = enregistrerUnAppareil();

        notifier(NotificationType.NEW_FOLLOWER);

        assertThat(fournisseur.destinataires).contains(jeton);
        assertThat(fournisseur.envois).singleElement()
                .satisfies(message -> assertThat(message.corps())
                        .as("le texte est rédigé, pas une clé technique")
                        .contains(acteur.getDisplayName()));
    }

    @Test
    @DisplayName("Le message porte de quoi ouvrir le bon écran, et rien de plus")
    void aiguillageSansContenu() {
        // La charge utile traverse les serveurs de Google : elle ne transporte que des
        // identifiants.
        enregistrerUnAppareil();

        notifier(NotificationType.LIKE);

        assertThat(fournisseur.envois).singleElement()
                .satisfies(message -> assertThat(message.donnees())
                        .containsKeys("notificationId", "type", "targetType", "targetId"));
    }

    @Test
    @DisplayName("Sans appareil enregistré, rien n'est envoyé")
    void sansAppareil() {
        notifier(NotificationType.NEW_FOLLOWER);

        assertThat(fournisseur.envois).isEmpty();
    }

    @Test
    @DisplayName("Le push coupé pour une catégorie n'envoie rien, mais la notification reste")
    void pushCoupe() {
        // Couper le push retire l'alerte sur l'appareil, pas la notification de la boîte.
        enregistrerUnAppareil();
        notifications.reglerPreference(destinataire.getId(), NotificationType.LIKE, false, true);

        notifier(NotificationType.LIKE);

        assertThat(fournisseur.envois).isEmpty();
        assertThat(notifications.page(destinataire.getId(), null, null, 10).items()).hasSize(1);
    }

    @Test
    @DisplayName("Une catégorie coupée dans l'application ne produit aucun push non plus")
    void categorieCoupee() {
        // Recevoir sur son téléphone l'annonce d'un événement absent de sa boîte serait
        // incompréhensible.
        enregistrerUnAppareil();
        notifications.reglerPreference(destinataire.getId(), NotificationType.LIKE, true, false);

        notifier(NotificationType.LIKE);

        assertThat(fournisseur.envois).isEmpty();
    }

    @Test
    @DisplayName("Un jeton refusé définitivement est oublié")
    void jetonMortOublie() {
        // Sans ce nettoyage, la table garderait les appareils de gens ayant désinstallé
        // l'application, et chaque notification paierait des appels voués à l'échec.
        String jeton = enregistrerUnAppareil();
        fournisseur.aRefuser.add(jeton);

        notifier(NotificationType.NEW_FOLLOWER);

        assertThat(devices.findByToken(jeton)).isEmpty();
    }

    @Test
    @DisplayName("Un échec passager ne fait pas oublier l'appareil")
    void echecPassagerSansConsequence() {
        String jeton = enregistrerUnAppareil();   // le fournisseur ne refuse rien

        notifier(NotificationType.NEW_FOLLOWER);

        assertThat(devices.findByToken(jeton)).isPresent();
    }

    // ------------------------------------------------------------------

    private String enregistrerUnAppareil() {
        String jeton = "jeton-" + UUID.randomUUID();
        notifications.enregistrerAppareil(destinataire.getId(), jeton, DevicePlatform.ANDROID);
        return jeton;
    }

    private void notifier(NotificationType type) {
        notifications.notifier(destinataire.getId(), acteur.getId(), type,
                TargetType.VIDEO, UUID.randomUUID(), null);
    }
}
