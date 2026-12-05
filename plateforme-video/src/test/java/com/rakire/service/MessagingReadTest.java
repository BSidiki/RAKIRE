package com.rakire.service;

import com.rakire.domain.enums.MessageKind;
import com.rakire.domain.messaging.Message;
import com.rakire.domain.user.User;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.UserRepository;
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

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Lecture d'une conversation : pagination, non-lus, sourdine, cloisonnement. */
@SpringBootTest
@Import(PostgresTestcontainer.class)
class MessagingReadTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @Autowired
    MessagingService messagerie;

    @Autowired
    UserService utilisateurs;

    @Autowired
    UserRepository users;

    private User alice;
    private User bakary;
    private UUID conversationId;

    @BeforeEach
    void setUp() {
        alice = TestUsers.active(users);
        bakary = TestUsers.active(users);
        utilisateurs.follow(alice.getId(), bakary.getId());
        utilisateurs.follow(bakary.getId(), alice.getId());
        conversationId = ecrire(alice, bakary, "Premier").getConversation().getId();
    }

    @Test
    @DisplayName("Les messages reçus comptent comme non lus, les siens non")
    void compteurDeNonLus() {
        // On ne se doit rien à soi-même : ses propres messages ne doivent pas gonfler
        // la pastille du destinataire.
        ecrire(alice, bakary, "Deuxième");
        ecrire(bakary, alice, "Réponse");

        assertThat(nonLus(bakary)).isEqualTo(2);
        assertThat(nonLus(alice)).isEqualTo(1);
    }

    @Test
    @DisplayName("Marquer lue remet le compteur à zéro")
    void marquerLue() {
        ecrire(alice, bakary, "Deuxième");

        messagerie.marquerLue(bakary.getId(), conversationId);

        assertThat(nonLus(bakary)).isZero();
    }

    @Test
    @DisplayName("La pagination ne renvoie pas deux fois le même message")
    void paginationCoherente() {
        for (int i = 0; i < 5; i++) {
            ecrire(alice, bakary, "Message " + i);
        }

        MessagingService.MessagePage premiere =
                messagerie.messages(bakary.getId(), conversationId, null, null, 2);
        assertThat(premiere.hasMore()).isTrue();

        String[] parties = com.rakire.graphql.Cursors.decode(premiere.nextCursor(), 2);
        MessagingService.MessagePage seconde = messagerie.messages(bakary.getId(), conversationId,
                java.time.Instant.parse(parties[0]), UUID.fromString(parties[1]), 2);

        assertThat(ids(seconde)).doesNotContainAnyElementsOf(ids(premiere));
    }

    @Test
    @DisplayName("Un tiers ne peut pas lire une conversation")
    void conversationCloisonnee() {
        // Le code doit être le même qu'une conversation inexistante : révéler qu'elle
        // existe dirait déjà que ces deux personnes se parlent.
        User curieux = TestUsers.active(users);

        assertThatThrownBy(() -> messagerie.messages(curieux.getId(), conversationId, null, null, 10))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    @DisplayName("Un tiers ne peut pas marquer une conversation lue")
    void tiersNePeutPasMarquer() {
        User curieux = TestUsers.active(users);

        assertThatThrownBy(() -> messagerie.marquerLue(curieux.getId(), conversationId))
                .isInstanceOf(ApiException.class);
    }

    @Test
    @DisplayName("La sourdine est propre à chaque participant")
    void sourdinePersonnelle() {
        // Mettre en sourdine est un réglage personnel : il n'a pas à s'imposer à l'autre.
        messagerie.mettreEnSourdine(alice.getId(), conversationId, true);

        assertThat(vueDe(alice).muted()).isTrue();
        assertThat(vueDe(bakary).muted()).isFalse();
    }

    @Test
    @DisplayName("La liste des conversations montre le dernier message")
    void listeAvecDernierMessage() {
        ecrire(bakary, alice, "Le plus récent");

        MessagingService.ConversationView vue = vueDe(alice);

        assertThat(vue.lastMessage().getContent()).isEqualTo("Le plus récent");
        assertThat(vue.otherUserId()).isEqualTo(bakary.getId());
    }

    // ------------------------------------------------------------------

    private Message ecrire(User de, User vers, String contenu) {
        return messagerie.envoyer(de.getId(), vers.getId(), MessageKind.TEXT, contenu, null, null);
    }

    private long nonLus(User qui) {
        return vueDe(qui).unreadCount();
    }

    private MessagingService.ConversationView vueDe(User qui) {
        return messagerie.mesConversations(qui.getId(), null, null, 50).items().stream()
                .filter(v -> v.conversation().getId().equals(conversationId))
                .findFirst()
                .orElseThrow();
    }

    private static List<UUID> ids(MessagingService.MessagePage page) {
        return page.items().stream().map(Message::getId).toList();
    }
}
