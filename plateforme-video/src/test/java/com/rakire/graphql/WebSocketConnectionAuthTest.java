package com.rakire.graphql;

import com.rakire.domain.enums.UserStatus;
import com.rakire.domain.user.User;
import com.rakire.repository.UserRepository;
import com.rakire.security.TokenService;
import com.rakire.support.GraphQlWsClients;
import com.rakire.support.PostgresTestcontainer;
import com.rakire.support.TestSecrets;
import com.rakire.support.TestUsers;
import com.rakire.support.UnknownKeyToken;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.graphql.client.WebSocketGraphQlClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Authentification de la connexion WebSocket elle-même : ce qui se joue dans le message
 * {@code connection_init}, avant tout abonnement.
 *
 * <p>Le contrôle d'accès des abonnements est couvert séparément par
 * {@link NotificationSubscriptionTest}.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(PostgresTestcontainer.class)
class WebSocketConnectionAuthTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @LocalServerPort
    int port;

    @Value("${app.auth.issuer}")
    String issuer;

    @Autowired
    UserRepository users;

    @Autowired
    TokenService tokenService;

    private WebSocketGraphQlClient client;

    @AfterEach
    void closeClient() {
        if (client != null) {
            client.stop().block(TIMEOUT);
            client = null;
        }
    }

    @Test
    @DisplayName("Une connexion sans jeton est acceptée en anonyme")
    void accepteUneConnexionAnonyme() {
        // Volontaire : le schéma prévoit des abonnements publics (liveActivity).
        // C'est l'abonnement privé qui doit être refusé, pas la connexion.
        client = GraphQlWsClients.at(port, null);

        assertThatCode(() -> client.start().block(TIMEOUT)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Un jeton signé avec une autre clé est refusé")
    void refuseUnJetonSigneAvecUneAutreCle() {
        client = GraphQlWsClients.bearer(port, UnknownKeyToken.create(issuer));

        assertThatThrownBy(() -> client.start().block(TIMEOUT))
                .as("un jeton non signé par le serveur ne doit jamais ouvrir de session")
                .isNotNull();
    }

    @Test
    @DisplayName("Un jeton valide ouvre la connexion")
    void accepteUnJetonValide() {
        client = GraphQlWsClients.bearer(port, accessTokenFor(TestUsers.active(users)));

        assertThatCode(() -> client.start().block(TIMEOUT)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Un compte banni est refusé, même avec un jeton encore valide")
    void refuseUnCompteBanni() {
        User user = TestUsers.active(users);
        String token = accessTokenFor(user);

        // Le JWT reste cryptographiquement valide jusqu'à 15 minutes après le bannissement :
        // c'est précisément le cas que la relecture du statut en base doit couvrir.
        user.setStatus(UserStatus.BANNED);
        users.save(user);

        client = GraphQlWsClients.bearer(port, token);

        assertThatThrownBy(() -> client.start().block(TIMEOUT)).isNotNull();
    }

    private String accessTokenFor(User user) {
        return tokenService.issue(user, UUID.randomUUID(), "test").accessToken();
    }
}
