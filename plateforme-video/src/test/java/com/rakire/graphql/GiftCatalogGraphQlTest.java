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
 * Le catalogue, lu comme l'application le lit, sans compte : lots et cadeaux sont publics.
 * C'est ce test qui aurait vu que {@code Gift.iconUrl} n'avait pas de résolveur.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(PostgresTestcontainer.class)
class GiftCatalogGraphQlTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @LocalServerPort
    int port;

    @Test
    @DisplayName("Les cadeaux se lisent avec leur code et leur icône ; les lots, triés par prix")
    void catalogue() {
        var tester = HttpGraphQlTester.create(WebTestClient.bindToServer()
                .baseUrl("http://localhost:" + port + "/graphql").build());

        var reponse = tester.document("""
                { gifts { id name code iconUrl category coinCost }
                  rakire: gifts(category: RAKIRE) { code }
                  coinPackages { coins priceXof } }""").execute();

        reponse.errors().verify();
        reponse.path("gifts[*].code").entityList(String.class)
                .satisfies(codes -> assertThat(codes).contains("kola", "balafon", "coeur"));
        reponse.path("gifts[0].iconUrl").entity(String.class)
                .satisfies(url -> assertThat(url).endsWith("gifts/coeur"));
        reponse.path("rakire[*].code").entityList(String.class)
                .satisfies(codes -> assertThat(codes).containsExactly("kola", "main-tendue"));
        reponse.path("coinPackages[*].priceXof").entityList(Long.class)
                .satisfies(prix -> assertThat(prix).containsExactly(200L, 500L, 1000L, 2500L, 5000L));
    }
}
