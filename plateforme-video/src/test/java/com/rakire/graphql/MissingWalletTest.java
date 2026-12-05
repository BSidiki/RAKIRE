package com.rakire.graphql;

import com.rakire.domain.user.User;
import com.rakire.error.ErrorCode;
import com.rakire.repository.UserRepository;
import com.rakire.repository.WalletRepository;
import com.rakire.security.TokenService;
import com.rakire.support.PostgresTestcontainer;
import com.rakire.support.TestSecrets;
import com.rakire.support.TestUsers;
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

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** R9 : un compte sans portefeuille reçoit un code exploitable, pas une erreur technique. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(PostgresTestcontainer.class)
class MissingWalletTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @LocalServerPort
    int port;

    @Autowired
    UserRepository users;

    @Autowired
    WalletRepository wallets;

    @Autowired
    TokenService tokenService;

    @Test
    @DisplayName("Sans portefeuille : un code NOT_FOUND exploitable, pas une erreur technique")
    void sansPortefeuille() {
        User sansPortefeuille = TestUsers.active(users);
        assertThat(wallets.findById(sansPortefeuille.getId())).isEmpty();

        HttpGraphQlTester tester = HttpGraphQlTester.create(WebTestClient.bindToServer()
                .baseUrl("http://localhost:" + port + "/graphql")
                .defaultHeader("Authorization", "Bearer "
                        + tokenService.issue(sansPortefeuille, UUID.randomUUID(), "test").accessToken())
                .build());

        var reponse = tester.document("{ me { user { username } wallet { coinBalance } } }").execute();
        reponse.errors().satisfy(erreurs -> assertThat(erreurs)
                .extracting(e -> String.valueOf(e.getExtensions().get("code")))
                .containsExactly(ErrorCode.NOT_FOUND.name()));
    }
}
