package com.rakire.graphql;

import com.rakire.domain.common.City;
import com.rakire.domain.enums.RemixType;
import com.rakire.domain.enums.VideoStatus;
import com.rakire.domain.enums.VideoVisibility;
import com.rakire.domain.sound.Sound;
import com.rakire.domain.user.User;
import com.rakire.domain.video.Video;
import com.rakire.repository.CityRepository;
import com.rakire.repository.SoundRepository;
import com.rakire.repository.UserRepository;
import com.rakire.repository.VideoRepository;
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

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Les relations d'une vidéo, lues par un vrai appel GraphQL, sans connexion.
 *
 * <p>{@code LazyRelationsRuleTest} vérifie qu'un résolveur existe ; celui-ci vérifie qu'il
 * fonctionne. Le point délicat est la lecture de l'identifiant sur un proxy Hibernate, qui
 * doit se faire sans initialiser le proxy — hors transaction, l'initialiser échouerait.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(PostgresTestcontainer.class)
class VideoRelationsGraphQlTest {

    private static final String LIRE = """
            query($id: ID!) {
              video(id: $id) {
                sound { title owner { username } }
                city { name }
                event { id }
                parentVideo { id author { username } }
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
    VideoRepository videos;

    @Autowired
    SoundRepository sounds;

    @Autowired
    CityRepository cities;

    private HttpGraphQlTester tester;
    private User createur;

    @BeforeEach
    void setUp() {
        createur = TestUsers.active(users);
        tester = HttpGraphQlTester.create(WebTestClient.bindToServer()
                .baseUrl("http://localhost:" + port + "/graphql").build());
    }

    @Test
    @DisplayName("Le son et la ville d'une vidéo se lisent sans erreur")
    void sonEtVille() {
        Sound son = new Sound();
        son.setOwner(createur);
        son.setTitle("Son original");
        son.setAudioKey("sounds/" + UUID.randomUUID() + ".m4a");
        son.setDurationMs(15_000);
        son = sounds.save(son);

        City ville = cities.findByCountryCodeOrderByNameAsc("BF").stream().findFirst()
                .orElseGet(() -> {
                    City nouvelle = new City();
                    nouvelle.setName("Ouagadougou");
                    nouvelle.setCountryCode("BF");
                    return cities.save(nouvelle);
                });

        Video video = video(null);
        video.setSound(son);
        video.setCity(ville);
        video = videos.save(video);

        var reponse = tester.document(LIRE).variable("id", video.getId())
                .execute().errors().verify();

        assertThat(reponse.path("video.sound.title").entity(String.class).get())
                .isEqualTo("Son original");
        assertThat(reponse.path("video.sound.owner.username").entity(String.class).get())
                .isEqualTo(createur.getUsername());
        assertThat(reponse.path("video.city.name").entity(String.class).get())
                .isEqualTo(ville.getName());
        reponse.path("video.event").valueIsNull();
    }

    @Test
    @DisplayName("La vidéo d'origine d'un duo se lit, auteur compris")
    void videoDOrigine() {
        Video origine = videos.save(video(null));
        Video duo = videos.save(video(origine));

        String auteur = tester.document(LIRE).variable("id", duo.getId())
                .execute().errors().verify()
                .path("video.parentVideo.author.username").entity(String.class).get();

        assertThat(auteur).isEqualTo(createur.getUsername());
    }

    @Test
    @DisplayName("Une vidéo sans relation rend des champs vides, pas une erreur")
    void sansRelation() {
        Video seule = videos.save(video(null));

        var reponse = tester.document(LIRE).variable("id", seule.getId())
                .execute().errors().verify();

        reponse.path("video.sound").valueIsNull();
        reponse.path("video.city").valueIsNull();
        reponse.path("video.parentVideo").valueIsNull();
    }

    private Video video(Video parent) {
        Video v = new Video();
        v.setAuthor(createur);
        v.setOriginalKey("uploads/" + createur.getId() + "/video/" + UUID.randomUUID());
        v.setStatus(VideoStatus.PUBLISHED);
        v.setVisibility(VideoVisibility.PUBLIC);
        v.setPublishedAt(Instant.now());
        v.setParentVideo(parent);
        // La base exige qu'une reprise dise de quelle sorte elle est.
        v.setRemix(parent == null ? null : RemixType.DUET);
        return v;
    }
}
