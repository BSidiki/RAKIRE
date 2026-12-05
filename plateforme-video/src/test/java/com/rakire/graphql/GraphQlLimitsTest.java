package com.rakire.graphql;

import com.rakire.support.PostgresTestcontainer;
import com.rakire.support.TestSecrets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.graphql.test.tester.HttpGraphQlTester;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Bornes de profondeur et de complexité (R5), vérifiées sur des requêtes anonymes : c'est
 * précisément ce qu'un inconnu peut envoyer, {@code /graphql} étant ouvert.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(PostgresTestcontainer.class)
class GraphQlLimitsTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @LocalServerPort
    int port;

    @Test
    @DisplayName("Une requête lourde de l'application passe : une page de vingt duels, tout compris")
    void requeteDeLApplication() {
        // La plus lourde de l'application : duels, alliances, participants, vidéos, sons.
        String duels = """
                { activeDuels(first: 20) { items {
                    id status votingEndsAt challengerVotes opponentVotes
                    alliance { id groupA { name } groupB { name } description forbiddenTopics }
                    challenger { id username displayName avatarUrl city { id name countryCode } followerCount }
                    opponent { id username displayName avatarUrl city { id name countryCode } followerCount }
                    challengeVideo { id caption thumbnailUrl playbackUrl
                      renditions { quality url bitrateKbps sizeBytes }
                      author { id username displayName avatarUrl city { id name } }
                      sound { id title owner { username } } hashtags likeCount commentCount }
                    responseVideo { id caption thumbnailUrl playbackUrl
                      renditions { quality url bitrateKbps sizeBytes }
                      author { id username displayName avatarUrl city { id name } }
                      sound { id title owner { username } } hashtags likeCount commentCount }
                    winner { id }
                  } nextCursor hasMore } }""";

        anonyme().document(duels).execute().errors().verify();
    }

    @Test
    @DisplayName("Une requête trop profonde est refusée avant toute lecture en base")
    void tropProfonde() {
        StringBuilder q = new StringBuilder("{ forYouFeed(first: 1) { items { ");
        for (int i = 0; i < 8; i++) q.append("author { videos(first: 1) { items { ");
        q.append("id");
        for (int i = 0; i < 8; i++) q.append(" } } }");
        q.append(" } } }");

        assertThat(erreurs(q.toString())).asString().containsIgnoringCase("depth");
    }

    @Test
    @DisplayName("Une boucle peu profonde mais démultipliée par les listes est refusée")
    void bouclePeuProfonde() {
        // Profondeur modeste, mais 50 × 50 × 50 vidéos : la complexité pondérée l'arrête.
        String boucle = """
                { forYouFeed(first: 50) { items { author {
                    videos(first: 50) { items { author {
                      videos(first: 50) { items { id caption } } } } } } } } }""";

        assertThat(erreurs(boucle)).asString().containsIgnoringCase("complexity");
    }

    // ------------------------------------------------------------------

    private java.util.List<?> erreurs(String document) {
        var reponse = anonyme().document(document).execute();
        java.util.List<Object> vues = new java.util.ArrayList<>();
        reponse.errors().satisfy(vues::addAll);
        return vues;
    }

    private HttpGraphQlTester anonyme() {
        return HttpGraphQlTester.create(WebTestClient.bindToServer()
                .baseUrl("http://localhost:" + port + "/graphql").build());
    }
}
