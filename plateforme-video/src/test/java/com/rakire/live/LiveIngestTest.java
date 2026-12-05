package com.rakire.live;

import com.rakire.domain.enums.LiveStatus;
import com.rakire.domain.enums.UserStatus;
import com.rakire.domain.live.LiveStream;
import com.rakire.domain.user.User;
import com.rakire.repository.LiveStreamRepository;
import com.rakire.repository.UserRepository;
import com.rakire.service.LiveService;
import com.rakire.service.LiveSignalJob;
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
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Le dialogue avec le serveur de diffusion (R33) : qui peut publier, et ce que deviennent
 * les directs quand leur image arrive, se perd ou ne revient pas.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(PostgresTestcontainer.class)
class LiveIngestTest {

    private static final String SECRET = "secret-de-test-du-serveur-de-diffusion";

    @DynamicPropertySource
    static void proprietes(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
        registry.add("app.live.hook-secret", () -> SECRET);
        registry.add("app.live.playback-base-url", () -> "http://diffusion.test:8888/");
    }

    @LocalServerPort
    int port;

    @Autowired
    LiveService lives;

    @Autowired
    LiveStreamRepository depot;

    @Autowired
    UserRepository users;

    @Autowired
    LiveSignalJob job;

    private User hote;
    private LiveStream live;
    private String cle;

    @BeforeEach
    void setUp() {
        hote = TestUsers.active(users);
        hote.setLiveEnabled(true);
        users.save(hote);
        var ouverture = lives.ouvrir(hote.getId(), "Direct", null, null);
        live = ouverture.live();
        cle = ouverture.streamKey();
        assertThat(ouverture.ingestUrl()).endsWith("/live/" + live.getId());
    }

    private String chemin() {
        return "live/" + live.getId();
    }

    private WebTestClient client() {
        return WebTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
    }

    private int autoriser(String secret, String action, String chemin, String requete) {
        return client().post()
                .uri(u -> u.path("/api/live/hooks/auth").queryParam("secret", secret).build())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("action", action, "path", chemin, "query", requete,
                        "user", "", "password", "", "ip", "127.0.0.1", "protocol", "rtmp"))
                .exchange()
                .returnResult(Void.class).getStatus().value();
    }

    private int signaler(String quoi, String secret) {
        return client().post()
                .uri(u -> u.path("/api/live/hooks/" + quoi).queryParam("path", chemin()).build())
                .header("X-Live-Secret", secret)
                .exchange()
                .returnResult(Void.class).getStatus().value();
    }

    private LiveStream relu() {
        return depot.findById(live.getId()).orElseThrow();
    }

    @Test
    @DisplayName("Publier exige le bon secret et la bonne clé, sur le chemin du direct")
    void publication() {
        assertThat(autoriser(SECRET, "publish", chemin(), "key=" + cle)).isEqualTo(200);

        assertThat(autoriser("mauvais", "publish", chemin(), "key=" + cle)).as("secret").isEqualTo(401);
        assertThat(autoriser(SECRET, "publish", chemin(), "key=fausse")).as("clé").isEqualTo(401);
        assertThat(autoriser(SECRET, "publish", chemin(), "")).as("sans clé").isEqualTo(401);
        assertThat(autoriser(SECRET, "publish", "live/" + java.util.UUID.randomUUID(), "key=" + cle))
                .as("la clé d'un direct ne publie pas sur un autre").isEqualTo(401);
        assertThat(autoriser(SECRET, "read", chemin(), "")).as("seule la publication passe ici")
                .isEqualTo(401);
    }

    @Test
    @DisplayName("Un direct terminé, ou dont l'hôte a été suspendu, ne se publie plus")
    void plusDePublication() {
        hote.setStatus(UserStatus.SUSPENDED);
        users.save(hote);
        assertThat(autoriser(SECRET, "publish", chemin(), "key=" + cle)).isEqualTo(401);

        hote.setStatus(UserStatus.ACTIVE);
        users.save(hote);
        lives.terminer(hote.getId(), live.getId());
        assertThat(autoriser(SECRET, "publish", chemin(), "key=" + cle)).isEqualTo(401);
    }

    @Test
    @DisplayName("Sans secret configuré côté serveur, tout est refusé")
    void secretVideRefuse() {
        assertThat(autoriser("", "publish", chemin(), "key=" + cle)).isEqualTo(401);
        assertThat(signaler("available", "")).isEqualTo(401);
    }

    @Test
    @DisplayName("L'image arrivée rend le direct lisible ; un signal perdu puis revenu ne coupe rien")
    void signal() {
        assertThat(lives.adresseDeLecture(relu())).isNull();

        assertThat(signaler("available", SECRET)).isEqualTo(200);
        assertThat(lives.adresseDeLecture(relu()))
                .isEqualTo("http://diffusion.test:8888/live/" + live.getId() + "/index.m3u8");

        assertThat(signaler("unavailable", SECRET)).isEqualTo(200);
        assertThat(relu().getSignalLostAt()).isNotNull();
        assertThat(signaler("available", SECRET)).isEqualTo(200);
        assertThat(relu().getSignalLostAt()).isNull();
        assertThat(relu().getStatus()).isEqualTo(LiveStatus.LIVE);
        assertThat(signaler("available", "mauvais")).isEqualTo(401);
    }

    @Test
    @DisplayName("Un signal perdu au-delà du délai de grâce termine le direct")
    void findeSignal() {
        signaler("available", SECRET);
        LiveStream l = relu();
        l.setSignalLostAt(Instant.now().minus(2, ChronoUnit.MINUTES));
        depot.save(l);

        job.terminerLesDirectsSansSignal();

        assertThat(relu().getStatus()).isEqualTo(LiveStatus.ENDED);
        assertThat(relu().getEndedAt()).isNotNull();
    }

    @Test
    @DisplayName("Une coupure plus courte que le délai de grâce laisse le direct en cours")
    void coupureCourte() {
        signaler("available", SECRET);
        signaler("unavailable", SECRET);

        job.terminerLesDirectsSansSignal();

        assertThat(relu().getStatus()).isEqualTo(LiveStatus.LIVE);
    }

    @Test
    @DisplayName("Un direct ouvert où aucune image n'arrive est clos au bout de cinq minutes")
    void abandon() {
        LiveStream l = relu();
        l.setStartedAt(Instant.now().minus(10, ChronoUnit.MINUTES));
        depot.save(l);

        job.terminerLesDirectsSansSignal();

        assertThat(relu().getStatus()).isEqualTo(LiveStatus.ENDED);
    }
}
