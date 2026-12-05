package com.rakire.graphql;

import com.rakire.domain.common.City;
import com.rakire.domain.user.User;
import com.rakire.repository.CityRepository;
import com.rakire.repository.UserRepository;
import com.rakire.security.TokenService;
import com.rakire.support.PostgresTestcontainer;
import com.rakire.support.TestSecrets;
import com.rakire.support.TestUsers;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Garde-fou contre le retour de R6.
 *
 * <p>Le principe : le nombre de requêtes SQL d'une page ne doit <strong>pas dépendre du
 * nombre de profils qu'elle contient</strong>. Un test qui se contenterait de vérifier le
 * résultat fonctionnel passerait tout aussi bien avec trente requêtes qu'avec cinq — et la
 * régression ne se verrait qu'en production, sur les connexions lentes que vise le produit.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@Import(PostgresTestcontainer.class)
class UserFieldsBatchingTest {

    private static final String RECHERCHE = """
            query($q: String!, $n: Int!) {
              searchUsers(query: $q, first: $n) {
                items { id username isFollowedByMe followsMe canMessage city { id name } }
              }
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
    CityRepository cities;

    @Autowired
    TokenService tokenService;

    @Autowired
    EntityManagerFactory entityManagerFactory;

    private HttpGraphQlTester tester;
    private String prefixe;

    @BeforeEach
    void setUp() {
        // (name, country_code) est unique : la ville est créée une fois pour toute la classe.
        City ville = cities.findByCountryCodeOrderByNameAsc("BF").stream().findFirst()
                .orElseGet(() -> {
                    City nouvelle = new City();
                    nouvelle.setName("Ouagadougou");
                    nouvelle.setCountryCode("BF");
                    return cities.save(nouvelle);
                });

        // Préfixe propre à cette exécution : les autres classes de test partagent la base.
        prefixe = "lot" + UUID.randomUUID().toString().substring(0, 6).replaceAll("[^a-z0-9]", "a");

        User visiteur = TestUsers.active(users);
        for (int i = 0; i < 12; i++) {
            User u = TestUsers.active(users);
            u.setUsername(prefixe + i);
            u.setCity(ville);
            users.save(u);
        }

        String jeton = tokenService.issue(visiteur, UUID.randomUUID(), "test").accessToken();
        tester = HttpGraphQlTester.create(
                WebTestClient.bindToServer()
                        .baseUrl("http://localhost:" + port + "/graphql")
                        .defaultHeader("Authorization", "Bearer " + jeton)
                        .build());
    }

    @Test
    @DisplayName("Le nombre de requêtes SQL ne croît pas avec la taille de la page")
    void nombreDeRequetesConstant() {
        rechercher(2);   // préchauffage : la première exécution initialise des caches

        long pourDeux = requetesPour(2);
        long pourDix = requetesPour(10);

        assertThat(pourDix)
                .as("""
                    Cinq fois plus de profils affichés doivent coûter le même nombre de \
                    requêtes. Un écart signifie qu'un champ a été résolu utilisateur par \
                    utilisateur : le remettre derrière un DataLoader (voir R6).""")
                .isEqualTo(pourDeux);
    }

    @Test
    @DisplayName("Une page de dix profils tient en une poignée de requêtes")
    void volumeDeRequetesRaisonnable() {
        rechercher(2);

        long requetes = requetesPour(10);

        // Recherche, relations sortantes, relations entrantes, blocages, visiteur, villes.
        assertThat(requetes)
                .as("une page complète ne doit coûter qu'une poignée de requêtes")
                .isLessThanOrEqualTo(8);
    }

    private long requetesPour(int taille) {
        Statistics stats = statistiques();
        stats.clear();
        List<String> noms = rechercher(taille);
        assertThat(noms).hasSize(taille);
        return stats.getPrepareStatementCount();
    }

    private List<String> rechercher(int taille) {
        return tester.document(RECHERCHE)
                .variable("q", prefixe)
                .variable("n", taille)
                .execute()
                .path("searchUsers.items[*].username")
                .entityList(String.class)
                .get();
    }

    private Statistics statistiques() {
        return entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
    }
}
