package com.rakire.graphql;

import com.rakire.domain.user.User;
import com.rakire.repository.UserRepository;
import com.rakire.security.TokenService;
import com.rakire.service.UserService;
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

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Abonnés et abonnements, parcourus page par page, par de vrais appels GraphQL.
 *
 * <p>R29 : la première page échouait sur PostgreSQL, un paramètre {@code Instant} nul testé
 * dans la requête ne pouvant pas être typé. Les tests de service ne le voyaient pas —
 * aucun ne demandait une première page sans curseur.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(PostgresTestcontainer.class)
class FollowListsGraphQlTest {

    private static final String ABONNES = """
            query($id: ID!, $n: Int!, $apres: String) {
              followers(userId: $id, first: $n, after: $apres) { items { id } nextCursor hasMore }
            }""";

    private static final String ABONNEMENTS = """
            query($id: ID!, $n: Int!, $apres: String) {
              following(userId: $id, first: $n, after: $apres) { items { id } nextCursor hasMore }
            }""";

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @LocalServerPort
    int port;

    @Autowired
    UserRepository users;

    @Autowired
    UserService utilisateurs;

    @Autowired
    TokenService tokenService;

    private User vedette;
    private final List<UUID> fans = new ArrayList<>();

    @BeforeEach
    void setUp() {
        vedette = TestUsers.active(users);
        fans.clear();
        for (int i = 0; i < 5; i++) {
            User fan = TestUsers.active(users);
            utilisateurs.follow(fan.getId(), vedette.getId());
            utilisateurs.follow(vedette.getId(), fan.getId());
            fans.add(fan.getId());
        }
    }

    @Test
    @DisplayName("Les abonnés se parcourent page par page, première page comprise")
    void abonnes() {
        assertThat(parcourir(ABONNES, "followers")).containsExactlyInAnyOrderElementsOf(fans);
    }

    @Test
    @DisplayName("Les abonnements se parcourent page par page, première page comprise")
    void abonnements() {
        assertThat(parcourir(ABONNEMENTS, "following")).containsExactlyInAnyOrderElementsOf(fans);
    }

    private List<UUID> parcourir(String document, String champ) {
        HttpGraphQlTester tester = HttpGraphQlTester.create(WebTestClient.bindToServer()
                .baseUrl("http://localhost:" + port + "/graphql")
                .defaultHeader("Authorization", "Bearer "
                        + tokenService.issue(vedette, UUID.randomUUID(), "test").accessToken())
                .build());
        List<UUID> vus = new ArrayList<>();
        String apres = null;
        for (int i = 0; i < 10; i++) {
            var reponse = tester.document(document)
                    .variable("id", vedette.getId().toString())
                    .variable("n", 2)
                    .variable("apres", apres)
                    .execute().errors().verify();
            reponse.path(champ + ".items[*].id").entityList(String.class).get()
                    .forEach(id -> vus.add(UUID.fromString(id)));
            if (!reponse.path(champ + ".hasMore").entity(Boolean.class).get()) break;
            apres = reponse.path(champ + ".nextCursor").entity(String.class).get();
        }
        assertThat(vus).doesNotHaveDuplicates();
        return vus;
    }
}
