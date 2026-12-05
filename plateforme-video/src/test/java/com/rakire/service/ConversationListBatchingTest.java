package com.rakire.service;

import com.rakire.domain.enums.MessageKind;
import com.rakire.domain.user.User;
import com.rakire.repository.UserRepository;
import com.rakire.support.PostgresTestcontainer;
import com.rakire.support.TestSecrets;
import com.rakire.support.TestUsers;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Garde-fou contre le retour de R44.
 *
 * <p>La liste des conversations est l'écran le plus rouvert de la messagerie. Elle coûtait
 * quatre requêtes par conversation : le nombre de requêtes d'une page ne doit plus dépendre
 * du nombre de conversations qu'elle contient. Et les compteurs regroupés doivent rester
 * exacts, conversation par conversation.
 */
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@Import(PostgresTestcontainer.class)
class ConversationListBatchingTest {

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

    @Autowired
    EntityManagerFactory entityManagerFactory;

    @Test
    @DisplayName("Le nombre de requêtes ne croît pas avec le nombre de conversations")
    void nombreDeRequetesConstant() {
        User moi = TestUsers.active(users);
        for (int i = 0; i < 10; i++) {
            conversationAvec(moi, 1);
        }
        messagerie.mesConversations(moi.getId(), null, null, 2); // préchauffage

        long pourDeux = requetes(moi, 2);
        long pourDix = requetes(moi, 10);

        assertThat(pourDix)
                .as("cinq fois plus de conversations doivent coûter autant de requêtes (R44)")
                .isEqualTo(pourDeux);
        assertThat(pourDix).as("une poignée de requêtes par page").isLessThanOrEqualTo(6);
    }

    @Test
    @DisplayName("Les non-lus regroupés restent exacts, conversation par conversation")
    void nonLusExacts() {
        User moi = TestUsers.active(users);
        User awa = conversationAvec(moi, 3);
        User kouka = conversationAvec(moi, 1);
        User lue = conversationAvec(moi, 2);

        // Une conversation lue, puis un nouveau message : seul celui-ci compte.
        UUID idLue = conversationId(moi, lue);
        messagerie.marquerLue(moi.getId(), idLue);
        messagerie.envoyer(lue.getId(), moi.getId(), MessageKind.TEXT, "encore là ?", null, null);
        // Mes propres messages ne comptent jamais comme non lus.
        messagerie.envoyer(moi.getId(), kouka.getId(), MessageKind.TEXT, "réponse", null, null);

        Map<UUID, Long> nonLus = messagerie.mesConversations(moi.getId(), null, null, 20)
                .items().stream()
                .collect(Collectors.toMap(v -> v.otherUserId(), v -> v.unreadCount()));

        assertThat(nonLus.get(awa.getId())).isEqualTo(3L);
        assertThat(nonLus.get(kouka.getId())).isEqualTo(1L);
        assertThat(nonLus.get(lue.getId())).isEqualTo(1L);
    }

    // ------------------------------------------------------------------

    private long requetes(User moi, int taille) {
        Statistics stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        stats.clear();
        assertThat(messagerie.mesConversations(moi.getId(), null, null, taille).items())
                .hasSize(taille);
        return stats.getPrepareStatementCount();
    }

    /** Une conversation où l'autre personne m'a écrit {@code messages} fois. */
    private User conversationAvec(User moi, int messages) {
        User autre = TestUsers.active(users);
        utilisateurs.follow(moi.getId(), autre.getId());
        utilisateurs.follow(autre.getId(), moi.getId());
        for (int i = 0; i < messages; i++) {
            messagerie.envoyer(autre.getId(), moi.getId(), MessageKind.TEXT, "message " + i,
                    null, null);
        }
        return autre;
    }

    private UUID conversationId(User moi, User autre) {
        return messagerie.mesConversations(moi.getId(), null, null, 50).items().stream()
                .filter(v -> v.otherUserId().equals(autre.getId()))
                .findFirst().orElseThrow().conversation().getId();
    }
}
