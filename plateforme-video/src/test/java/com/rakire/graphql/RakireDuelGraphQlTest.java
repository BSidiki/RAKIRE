package com.rakire.graphql;

import com.rakire.domain.rakire.RakireAlliance;
import com.rakire.domain.user.User;
import com.rakire.domain.video.Video;
import com.rakire.repository.UserRepository;
import com.rakire.security.TokenService;
import com.rakire.support.PostgresTestcontainer;
import com.rakire.support.RakireFixtures;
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

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Le cycle d'un duel rakiré, par de vrais appels GraphQL, avant d'y brancher l'écran.
 *
 * <p>Les tests de service couvraient déjà les règles (consentement, vote unique…) ; aucun
 * n'appelait ces opérations par GraphQL, là où se sont révélés les défauts du reste de
 * l'application — premières pages, relations non chargées.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({PostgresTestcontainer.class, RakireFixtures.class})
class RakireDuelGraphQlTest {

    private static final String DUEL = """
            fragment Duel on RakireDuel {
              id status challengerVotes opponentVotes votingEndsAt
              alliance { groupA { name } groupB { name } }
              challenger { username }
              opponent { username }
              challengeVideo { id author { username } }
              responseVideo { id author { username } }
              winner { username }
              myVote { username }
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

    @Autowired
    RakireFixtures fixtures;

    private User awa;
    private User kouka;
    private RakireAlliance alliance;
    private Video defi;
    private Video reponse;

    @BeforeEach
    void setUp() {
        awa = TestUsers.active(users);
        kouka = TestUsers.active(users);
        alliance = fixtures.alliance();
        defi = fixtures.videoPublique(awa);
        reponse = fixtures.videoPublique(kouka);
    }

    @Test
    @DisplayName("Les alliances actives se lisent, groupes compris")
    void alliances() {
        List<Map<String, Object>> liste = anonyme()
                .document("{ rakireAlliances { id groupA { name } groupB { name } } }")
                .execute().errors().verify()
                .path("rakireAlliances").entityList(Object.class).get().stream()
                .map(o -> (Map<String, Object>) o).toList();

        assertThat(liste).anySatisfy(a ->
                assertThat(a.get("id")).isEqualTo(alliance.getId().toString()));
    }

    @Test
    @DisplayName("Défi, invitation, acceptation, liste publique, vote : le cycle complet")
    void cycleComplet() {
        // 1. Awa défie Kouka.
        String duelId = en(awa).document(DUEL + """
                        mutation($adv: ID!, $all: ID!, $vid: ID!) {
                          challengeRakire(opponentId: $adv, allianceId: $all, challengeVideoId: $vid) { ...Duel }
                        }""")
                .variable("adv", kouka.getId()).variable("all", alliance.getId())
                .variable("vid", defi.getId())
                .execute().errors().verify()
                .path("challengeRakire.id").entity(String.class).get();

        // 2. Kouka voit l'invitation, et l'auteur de la vidéo de défi.
        var invitations = en(kouka).document(DUEL + "{ myDuelInvitations { ...Duel } }")
                .execute().errors().verify();
        assertThat(invitations.path("myDuelInvitations[0].id").entity(String.class).get())
                .isEqualTo(duelId);
        assertThat(invitations.path("myDuelInvitations[0].challengeVideo.author.username")
                .entity(String.class).get()).isEqualTo(awa.getUsername());

        // 3. Kouka accepte avec sa propre vidéo : le duel existe.
        String statut = en(kouka).document(DUEL + """
                        mutation($d: ID!, $v: ID!) { acceptRakire(duelId: $d, responseVideoId: $v) { ...Duel } }""")
                .variable("d", duelId).variable("v", reponse.getId())
                .execute().errors().verify()
                .path("acceptRakire.status").entity(String.class).get();
        assertThat(statut).isEqualTo("ACTIVE");

        // 4. Liste publique des duels en cours, première page (le piège R29).
        List<?> actifs = anonyme().document(DUEL + "{ activeDuels(first: 50) { items { ...Duel } hasMore } }")
                .execute().errors().verify()
                .path("activeDuels.items").entityList(Object.class).get();
        assertThat(actifs).isNotEmpty();

        // 5. Un tiers vote pour Awa.
        User votant = TestUsers.active(users);
        var vote = en(votant).document(DUEL + """
                        mutation($d: ID!, $pour: ID!) { voteRakire(duelId: $d, forUserId: $pour) { ...Duel } }""")
                .variable("d", duelId).variable("pour", awa.getId())
                .execute().errors().verify();
        assertThat(vote.path("voteRakire.challengerVotes").entity(Integer.class).get()).isEqualTo(1);
        assertThat(vote.path("voteRakire.myVote.username").entity(String.class).get())
                .isEqualTo(awa.getUsername());

        // 6. Relu par identifiant : tout est là, rien ne manque.
        var relu = en(votant).document(DUEL + "query($d: ID!) { rakireDuel(id: $d) { ...Duel } }")
                .variable("d", duelId)
                .execute().errors().verify();
        assertThat(relu.path("rakireDuel.responseVideo.author.username").entity(String.class).get())
                .isEqualTo(kouka.getUsername());
        assertThat(relu.path("rakireDuel.alliance.groupA.name").entity(String.class).get())
                .isNotBlank();
    }

    @Test
    @DisplayName("Un participant ne vote pas dans son propre duel")
    void participantNeVotePas() {
        String duelId = duelAccepte();

        en(awa).document("mutation($d: ID!, $pour: ID!) { voteRakire(duelId: $d, forUserId: $pour) { id } }")
                .variable("d", duelId).variable("pour", awa.getId())
                .execute()
                .errors().satisfy(erreurs -> assertThat(erreurs).isNotEmpty());
    }

    @Test
    @DisplayName("Refuser une invitation ne crée aucun duel")
    void refus() {
        String duelId = defier();

        String statut = en(kouka).document("mutation($d: ID!) { declineRakire(duelId: $d) { status } }")
                .variable("d", duelId)
                .execute().errors().verify()
                .path("declineRakire.status").entity(String.class).get();

        assertThat(statut).isEqualTo("DECLINED");
        List<?> invitations = en(kouka).document("{ myDuelInvitations { id } }")
                .execute().errors().verify()
                .path("myDuelInvitations").entityList(Object.class).get();
        assertThat(invitations).isEmpty();
    }

    // ------------------------------------------------------------------

    private String defier() {
        return en(awa).document("""
                        mutation($adv: ID!, $all: ID!, $vid: ID!) {
                          challengeRakire(opponentId: $adv, allianceId: $all, challengeVideoId: $vid) { id }
                        }""")
                .variable("adv", kouka.getId()).variable("all", alliance.getId())
                .variable("vid", defi.getId())
                .execute().errors().verify()
                .path("challengeRakire.id").entity(String.class).get();
    }

    private String duelAccepte() {
        String duelId = defier();
        en(kouka).document("mutation($d: ID!, $v: ID!) { acceptRakire(duelId: $d, responseVideoId: $v) { id } }")
                .variable("d", duelId).variable("v", reponse.getId())
                .execute().errors().verify();
        return duelId;
    }

    private HttpGraphQlTester en(User user) {
        String jeton = tokenService.issue(user, UUID.randomUUID(), "test").accessToken();
        return HttpGraphQlTester.create(WebTestClient.bindToServer()
                .baseUrl("http://localhost:" + port + "/graphql")
                .defaultHeader("Authorization", "Bearer " + jeton).build());
    }

    private HttpGraphQlTester anonyme() {
        return HttpGraphQlTester.create(WebTestClient.bindToServer()
                .baseUrl("http://localhost:" + port + "/graphql").build());
    }
}
