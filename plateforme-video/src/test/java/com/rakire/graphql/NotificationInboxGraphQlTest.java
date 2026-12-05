package com.rakire.graphql;

import com.rakire.domain.user.User;
import com.rakire.repository.UserRepository;
import com.rakire.security.TokenService;
import com.rakire.support.PostgresTestcontainer;
import com.rakire.support.TestSecrets;
import com.rakire.support.TestUsers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.graphql.test.tester.HttpGraphQlTester;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * La boîte de notifications, lue par un vrai appel GraphQL.
 *
 * <p>L'abonnement temps réel est couvert par {@code NotificationSubscriptionTest} ; la boîte
 * paginée ne l'était pas, et c'est précisément à ce niveau — premières pages, relations —
 * que se sont révélés les défauts de la journée. L'application mobile s'appuie sur elle.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(PostgresTestcontainer.class)
class NotificationInboxGraphQlTest {

    private static final String BOITE = """
            query($n: Int!, $apres: String) {
              notifications(first: $n, after: $apres) {
                items { id type text read actor { username } }
                nextCursor
                hasMore
              }
              me { unreadNotificationCount }
            }
            """;

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @LocalServerPort
    int port;

    @Autowired
    UserRepository users;

    @Autowired
    TokenService tokenService;

    private User destinataire;
    private HttpGraphQlTester boite;

    @BeforeEach
    void setUp() {
        destinataire = TestUsers.active(users);
        boite = testeurPour(destinataire);
    }

    @Test
    @DisplayName("Une boîte vide se lit sans erreur")
    void boiteVide() {
        List<?> items = boite.document(BOITE).variable("n", 10)
                .execute().errors().verify()
                .path("notifications.items").entityList(Object.class).get();
        assertThat(items).isEmpty();
    }

    @Test
    @DisplayName("Un nouvel abonné apparaît, avec son auteur et un texte composé")
    void nouvelAbonne() {
        User abonne = TestUsers.active(users);
        suivre(abonne, destinataire);

        // La notification est écrite après la validation de la transaction : on l'attend.
        await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> {
            var reponse = boite.document(BOITE).variable("n", 10).execute().errors().verify();
            assertThat(reponse.path("notifications.items[0].type").entity(String.class).get())
                    .isEqualTo("NEW_FOLLOWER");
            assertThat(reponse.path("notifications.items[0].actor.username")
                    .entity(String.class).get()).isEqualTo(abonne.getUsername());
            assertThat(reponse.path("notifications.items[0].text").entity(String.class).get())
                    .isNotBlank();
            assertThat(reponse.path("me.unreadNotificationCount").entity(Integer.class).get())
                    .isEqualTo(1);
        });
    }

    @Test
    @DisplayName("Tout marquer lu remet le compteur à zéro")
    void toutMarquerLu() {
        suivre(TestUsers.active(users), destinataire);
        suivre(TestUsers.active(users), destinataire);
        await().atMost(Duration.ofSeconds(5)).until(() -> nonLues() == 2);

        Integer marquees = boite.document("mutation { markAllNotificationsRead }")
                .execute().errors().verify()
                .path("markAllNotificationsRead").entity(Integer.class).get();

        assertThat(marquees).isEqualTo(2);
        assertThat(nonLues()).isZero();
    }

    @Test
    @DisplayName("Les pages se suivent grâce au curseur")
    void pageSuivante() {
        for (int i = 0; i < 3; i++) {
            suivre(TestUsers.active(users), destinataire);
        }
        await().atMost(Duration.ofSeconds(5)).until(() -> nonLues() == 3);

        String curseur = boite.document(BOITE).variable("n", 2)
                .execute().errors().verify()
                .path("notifications.nextCursor").entity(String.class).get();
        List<?> suite = boite.document(BOITE).variable("n", 2).variable("apres", curseur)
                .execute().errors().verify()
                .path("notifications.items").entityList(Object.class).get();

        assertThat(suite).hasSize(1);
    }

    private int nonLues() {
        return boite.document(BOITE).variable("n", 1).execute().errors().verify()
                .path("me.unreadNotificationCount").entity(Integer.class).get();
    }

    private void suivre(User qui, User cible) {
        testeurPour(qui).document("mutation($id: ID!) { follow(userId: $id) { id } }")
                .variable("id", cible.getId())
                .execute().errors().verify();
    }

    private HttpGraphQlTester testeurPour(User user) {
        String jeton = tokenService.issue(user, UUID.randomUUID(), "test").accessToken();
        return HttpGraphQlTester.create(WebTestClient.bindToServer()
                .baseUrl("http://localhost:" + port + "/graphql")
                .defaultHeader("Authorization", "Bearer " + jeton)
                .build());
    }
}
