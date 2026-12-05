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

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Les villes du Burkina existent dès l'installation (migration V8).
 *
 * <p>La table était vide : aucun compte ne pouvait choisir sa ville, et le classement par
 * ville comme le bonus « même ville » du fil restaient sans effet, sans qu'aucune erreur
 * ne le signale.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(PostgresTestcontainer.class)
class CitiesGraphQlTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @LocalServerPort
    int port;

    @Test
    @DisplayName("La liste publique des villes du Burkina n'est pas vide, et garde ses accents")
    void villesDuBurkina() {
        List<String> noms = HttpGraphQlTester.create(WebTestClient.bindToServer()
                        .baseUrl("http://localhost:" + port + "/graphql").build())
                .document("{ cities(countryCode: \"bf\") { name countryCode } }")
                .execute().errors().verify()
                .path("cities[*].name").entityList(String.class).get();

        assertThat(noms).contains("Ouagadougou", "Bobo-Dioulasso", "Dédougou",
                "Fada N'Gourma", "Ziniaré");
        // Triées par nom : c'est ce que montre la liste déroulante des réglages.
        assertThat(noms).isSortedAccordingTo(String::compareTo);
    }
}
