package com.rakire.service;

import com.rakire.domain.enums.DmPolicy;
import com.rakire.domain.enums.MessageKind;
import com.rakire.domain.enums.VideoVisibility;
import com.rakire.domain.messaging.Message;
import com.rakire.domain.user.User;
import com.rakire.domain.video.Video;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.ConversationRepository;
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

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** L'envoi d'un message, et qui a le droit d'écrire à qui. */
@SpringBootTest
@Import({PostgresTestcontainer.class, RakireFixtures.class})
class MessagingServiceTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @Autowired
    MessagingService messagerie;

    @Autowired
    UserService utilisateurs;

    @Autowired
    RakireFixtures fixtures;

    @Autowired
    ConversationRepository conversations;

    @Autowired
    UserRepository users;

    private User expediteur;
    private User destinataire;

    @BeforeEach
    void setUp() {
        expediteur = TestUsers.active(users);
        destinataire = TestUsers.active(users);
        // La préférence par défaut est MUTUAL : sans abonnement réciproque, personne ne
        // peut écrire à personne. C'est le comportement voulu, vérifié plus bas.
        utilisateurs.follow(expediteur.getId(), destinataire.getId());
        utilisateurs.follow(destinataire.getId(), expediteur.getId());
    }

    @Test
    @DisplayName("Par défaut, deux inconnus ne peuvent pas s'écrire")
    void inconnusNePeuventPasSecrire() {
        // Le défaut de dmPolicy est MUTUAL : la messagerie n'est pas ouverte à tous, et
        // ce choix protecteur ne doit pas se perdre au fil des évolutions.
        User inconnu = TestUsers.active(users);

        assertThatThrownBy(() -> messagerie.envoyer(expediteur.getId(), inconnu.getId(),
                MessageKind.TEXT, "Bonjour", null, null))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.MESSAGING_NOT_ALLOWED);
    }

    @Test
    @DisplayName("Le premier message crée la conversation")
    void premierMessage() {
        Message message = ecrire("Bonjour !");

        assertThat(message.getContent()).isEqualTo("Bonjour !");
        assertThat(message.getConversation().getLastMessageAt()).isNotNull();
    }

    @Test
    @DisplayName("Une seule conversation par paire, quel que soit le sens")
    void uneSeuleConversation() {
        // Deux conversations parallèles pour la même paire ne se rejoindraient jamais :
        // chacun verrait la moitié de l'échange.
        Message aller = ecrire("De moi vers toi");
        Message retour = messagerie.envoyer(destinataire.getId(), expediteur.getId(),
                MessageKind.TEXT, "Et retour", null, null);

        // Sur le couple de messages, et non sur un décompte global : les classes de test
        // partagent une base, et les conversations des autres cas s'y trouvent aussi.
        assertThat(retour.getConversation().getId()).isEqualTo(aller.getConversation().getId());
        String cle = MessagingService.clePaire(expediteur.getId(), destinataire.getId());
        assertThat(conversations.findByPairKey(cle))
                .get()
                .extracting(c -> c.getId())
                .isEqualTo(aller.getConversation().getId());
    }

    @Test
    @DisplayName("On ne s'écrit pas à soi-même")
    void pasDeMessageASoi() {
        assertThatThrownBy(() -> messagerie.envoyer(expediteur.getId(), expediteur.getId(),
                MessageKind.TEXT, "Coucou", null, null))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.SELF_ACTION);
    }

    @Test
    @DisplayName("Un blocage ferme l'échange")
    void blocageFerme() {
        utilisateurs.block(destinataire.getId(), expediteur.getId());

        assertThatThrownBy(() -> ecrire("Tu me lis ?"))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.MESSAGING_NOT_ALLOWED);
    }

    @Test
    @DisplayName("La préférence du destinataire est respectée")
    void preferenceRespectee() {
        destinataire.setDmPolicy(DmPolicy.NOBODY);
        users.save(destinataire);

        assertThatThrownBy(() -> ecrire("Bonjour"))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.MESSAGING_NOT_ALLOWED);
    }

    @Test
    @DisplayName("Le droit d'écrire est revérifié à chaque message")
    void droitReverifie() {
        // Une conversation ouverte ne donne pas un droit acquis : un blocage peut
        // survenir entre deux messages, et doit prendre effet immédiatement.
        ecrire("Premier message");
        utilisateurs.block(destinataire.getId(), expediteur.getId());

        assertThatThrownBy(() -> ecrire("Second message"))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.MESSAGING_NOT_ALLOWED);
    }

    @Test
    @DisplayName("Un message texte vide est refusé")
    void messageVide() {
        assertThatThrownBy(() -> ecrire("   "))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.VALIDATION);
    }

    @Test
    @DisplayName("Partager une vidéo publique fonctionne")
    void partagerUneVideo() {
        Video publique = fixtures.videoPublique(expediteur);

        Message message = messagerie.envoyer(expediteur.getId(), destinataire.getId(),
                MessageKind.VIDEO_SHARE, null, publique.getId(), null);

        assertThat(message.getSharedVideo().getId()).isEqualTo(publique.getId());
    }

    @Test
    @DisplayName("Partager une vidéo privée est refusé")
    void partagerUneVideoPrivee() {
        // Sans ce contrôle, envoyer le lien d'une vidéo privée la rendrait lisible par
        // ce détour.
        Video privee = fixtures.video(expediteur, VideoVisibility.PRIVATE);

        assertThatThrownBy(() -> messagerie.envoyer(expediteur.getId(), destinataire.getId(),
                MessageKind.VIDEO_SHARE, null, privee.getId(), null))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    @DisplayName("Un partage sans vidéo est refusé")
    void partageSansVideo() {
        assertThatThrownBy(() -> messagerie.envoyer(expediteur.getId(), destinataire.getId(),
                MessageKind.VIDEO_SHARE, null, null, null))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.VALIDATION);
    }

    @Test
    @DisplayName("Écrire à un compte inexistant échoue sans révéler quoi que ce soit")
    void destinataireInconnu() {
        assertThatThrownBy(() -> messagerie.envoyer(expediteur.getId(), UUID.randomUUID(),
                MessageKind.TEXT, "Bonjour", null, null))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    private Message ecrire(String contenu) {
        return messagerie.envoyer(expediteur.getId(), destinataire.getId(),
                MessageKind.TEXT, contenu, null, null);
    }
}
