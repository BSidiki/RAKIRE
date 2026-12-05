package com.rakire.graphql;

import com.rakire.domain.enums.NotificationType;
import com.rakire.domain.notification.Notification;
import com.rakire.domain.user.User;
import com.rakire.error.ErrorCode;
import com.rakire.repository.NotificationRepository;
import com.rakire.repository.UserRepository;
import com.rakire.security.TokenService;
import com.rakire.service.NotificationPublisher;
import com.rakire.support.GraphQlWsClients;
import com.rakire.support.PostgresTestcontainer;
import com.rakire.support.TestSecrets;
import com.rakire.support.TestUsers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.graphql.client.SubscriptionErrorException;
import org.springframework.graphql.client.WebSocketGraphQlClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Contrôle d'accès et filtrage de l'abonnement {@code notificationReceived}.
 *
 * <p>L'authentification de la connexion elle-même est couverte par
 * {@link WebSocketConnectionAuthTest}.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(PostgresTestcontainer.class)
class NotificationSubscriptionTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    private static final String SUBSCRIPTION = """
            subscription { notificationReceived { id type text read createdAt } }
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
    NotificationRepository notifications;

    @Autowired
    TokenService tokenService;

    @Autowired
    NotificationPublisher publisher;

    private WebSocketGraphQlClient client;

    @AfterEach
    void closeClient() {
        if (client != null) {
            client.stop().block(TIMEOUT);
            client = null;
        }
    }

    @Test
    @DisplayName("Un visiteur anonyme ne peut pas s'abonner à des notifications")
    void refuseUnAbonnementAnonyme() {
        client = GraphQlWsClients.at(port, null);
        client.start().block(TIMEOUT);

        StepVerifier.create(subscribe())
                .expectErrorSatisfies(error -> assertThat(codesOf(error))
                        .as("le client doit recevoir un code exploitable, pas un INTERNAL_ERROR")
                        .containsExactly(ErrorCode.UNAUTHENTICATED.name()))
                .verify(TIMEOUT);
    }

    @Test
    @DisplayName("L'abonné reçoit ses notifications, et seulement les siennes")
    void neRecoitQueSesPropresNotifications() {
        User destinataire = TestUsers.active(users);
        User autre = TestUsers.active(users);

        client = GraphQlWsClients.bearer(port,
                tokenService.issue(destinataire, UUID.randomUUID(), "test").accessToken());
        client.start().block(TIMEOUT);

        StepVerifier.create(subscribe())
                // Laisse le serveur enregistrer l'abonnement avant de publier.
                .thenAwait(Duration.ofMillis(500))
                .then(() -> {
                    publisher.publish(saved(autre, "pour quelqu'un d'autre"));
                    publisher.publish(saved(destinataire, "pour moi"));
                })
                .assertNext(notification -> {
                    // Si le filtrage par destinataire était défaillant, c'est la notification
                    // de l'autre utilisateur qui arriverait ici en premier.
                    assertThat(notification.get("text")).isEqualTo("pour moi");
                    assertThat(notification.get("read")).isEqualTo(false);
                    assertThat(notification.get("type")).isEqualTo(NotificationType.SYSTEM.name());
                })
                .thenCancel()
                .verify(TIMEOUT);
    }

    private Flux<Map> subscribe() {
        return client.document(SUBSCRIPTION)
                .executeSubscription()
                .map(response -> response.field("notificationReceived").toEntity(Map.class));
    }

    /** Codes d'erreur (extensions.code) renvoyés au client lors de l'échec d'un abonnement. */
    private static List<String> codesOf(Throwable error) {
        assertThat(error).isInstanceOf(SubscriptionErrorException.class);
        return ((SubscriptionErrorException) error).getErrors().stream()
                .map(e -> String.valueOf(e.getExtensions().get("code")))
                .toList();
    }

    /**
     * Le texte n'est plus stocké : il est composé à la lecture par {@code NotificationTexts}
     * à partir du type et de {@code data}. Pour le type SYSTEM, le libellé reprend tel quel
     * l'extrait déposé ici.
     */
    private Notification saved(User recipient, String texte) {
        Notification notification = new Notification();
        notification.setRecipientId(recipient.getId());
        notification.setType(NotificationType.SYSTEM);
        notification.setData(Map.of("extrait", texte));
        return notifications.save(notification);
    }
}
