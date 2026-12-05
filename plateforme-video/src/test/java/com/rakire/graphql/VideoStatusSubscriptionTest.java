package com.rakire.graphql;

import com.rakire.domain.enums.VideoRejectionReason;
import com.rakire.domain.enums.VideoStatus;
import com.rakire.domain.enums.VideoVisibility;
import com.rakire.domain.user.User;
import com.rakire.domain.video.Video;
import com.rakire.error.ErrorCode;
import com.rakire.repository.UserRepository;
import com.rakire.repository.VideoRepository;
import com.rakire.security.TokenService;
import com.rakire.service.VideoStatusPublisher;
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
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@code videoStatusChanged} : l'auteur apprend que sa vidéo est publiée, ou refusée et
 * pourquoi.
 *
 * <p>L'abonnement existait dans le schéma sans implémentation : l'application attendait
 * une nouvelle qui ne venait jamais, et annonçait « publiée » une vidéo refusée.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(PostgresTestcontainer.class)
class VideoStatusSubscriptionTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    private static final String SUBSCRIPTION = """
            subscription($id: ID!) { videoStatusChanged(videoId: $id) { id status rejectionReason } }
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
    VideoRepository videos;

    @Autowired
    TokenService tokenService;

    @Autowired
    VideoStatusPublisher statuts;

    private WebSocketGraphQlClient client;

    @AfterEach
    void fermer() {
        if (client != null) {
            client.stop().block(TIMEOUT);
            client = null;
        }
    }

    @Test
    @DisplayName("L'auteur reçoit l'état courant, puis le refus avec son motif")
    void refusAvecMotif() {
        User auteur = TestUsers.active(users);
        Video video = video(auteur);
        connecter(auteur);

        StepVerifier.create(abonner(video.getId()))
                // L'état courant d'abord : un refus arrivé avant l'abonnement ne se perd pas.
                .assertNext(v -> assertThat(v.get("status")).isEqualTo("PROCESSING"))
                .then(() -> {
                    video.setStatus(VideoStatus.REJECTED);
                    video.setRejectionReason(VideoRejectionReason.TOO_LONG);
                    videos.save(video);
                    statuts.publish(video.getId());
                })
                .assertNext(v -> {
                    assertThat(v.get("status")).isEqualTo("REJECTED");
                    // Le motif est réservé à l'auteur : il doit lui parvenir par WebSocket
                    // aussi, pas seulement par une requête HTTP.
                    assertThat(v.get("rejectionReason")).isEqualTo("TOO_LONG");
                })
                .thenCancel()
                .verify(TIMEOUT);
    }

    @Test
    @DisplayName("La vidéo de quelqu'un d'autre répond comme une vidéo inexistante")
    void videoDAutrui() {
        Video video = video(TestUsers.active(users));
        connecter(TestUsers.active(users));

        StepVerifier.create(abonner(video.getId()))
                .expectErrorSatisfies(e -> assertThat(
                        ((SubscriptionErrorException) e).getErrors().getFirst()
                                .getExtensions().get("code"))
                        .isEqualTo(ErrorCode.NOT_FOUND.name()))
                .verify(TIMEOUT);
    }

    @Test
    @DisplayName("Un masquage par la modération ne passe pas par ce canal")
    void moderation() {
        // REJECTED sans motif : c'est la modération. L'auteur n'en apprend rien ici.
        User auteur = TestUsers.active(users);
        Video video = video(auteur);
        video.setStatus(VideoStatus.REJECTED);
        videos.save(video);
        connecter(auteur);

        StepVerifier.create(abonner(video.getId()))
                .expectSubscription()
                .expectNoEvent(Duration.ofMillis(800))
                .thenCancel()
                .verify(TIMEOUT);
    }

    private void connecter(User user) {
        client = GraphQlWsClients.bearer(port,
                tokenService.issue(user, UUID.randomUUID(), "test").accessToken());
        client.start().block(TIMEOUT);
    }

    private Flux<Map> abonner(UUID videoId) {
        return client.document(SUBSCRIPTION)
                .variable("id", videoId)
                .executeSubscription()
                .map(r -> r.field("videoStatusChanged").toEntity(Map.class));
    }

    private Video video(User auteur) {
        Video v = new Video();
        v.setAuthor(auteur);
        v.setOriginalKey("uploads/" + auteur.getId() + "/video/" + UUID.randomUUID());
        v.setStatus(VideoStatus.PROCESSING);
        v.setVisibility(VideoVisibility.PUBLIC);
        return videos.save(v);
    }
}
