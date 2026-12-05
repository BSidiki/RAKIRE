package com.rakire.graphql;

import com.rakire.security.TokenService;
import com.rakire.domain.enums.VideoStatus;
import com.rakire.domain.enums.VideoVisibility;
import com.rakire.domain.user.User;
import com.rakire.domain.video.Video;
import com.rakire.domain.video.Comment;
import com.rakire.repository.CommentRepository;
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
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Les commentaires, lus par un vrai appel GraphQL.
 *
 * <p>Deux défauts vivaient ici sans qu'aucun test les voie, parce que les tests de service
 * lisent les commentaires <strong>dans</strong> la transaction :
 * <ul>
 *   <li>la première page échouait sur PostgreSQL, même pour une vidéo sans commentaire, à
 *       cause d'un {@code :apresDate is null} sur un paramètre {@code Instant} (R29) ;</li>
 *   <li>l'auteur, chargé paresseusement, était lu par GraphQL après la fermeture de la
 *       transaction ({@code open-in-view} est désactivé).</li>
 * </ul>
 * Seul un appel HTTP complet reproduit les deux.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(PostgresTestcontainer.class)
class CommentsGraphQlTest {

    private static final String LIRE = """
            query($id: ID!, $n: Int!, $apres: String) {
              video(id: $id) {
                comments(first: $n, after: $apres) {
                  items { id content author { username } }
                  nextCursor
                  hasMore
                }
              }
            }
            """;

    private static final String COMMENTER = """
            mutation($id: ID!, $texte: String!, $parent: ID) {
              addComment(videoId: $id, content: $texte, parentId: $parent) { id }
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
    TokenService tokenService;

    @Autowired
    CommentRepository commentRepository;

    private HttpGraphQlTester tester;
    private User commentateur;
    private Video video;

    @BeforeEach
    void setUp() {
        User auteur = TestUsers.active(users);
        commentateur = TestUsers.active(users);

        Video v = new Video();
        v.setAuthor(auteur);
        v.setOriginalKey("uploads/" + auteur.getId() + "/video/" + UUID.randomUUID());
        v.setStatus(VideoStatus.PUBLISHED);
        v.setVisibility(VideoVisibility.PUBLIC);
        v.setPublishedAt(Instant.now());
        video = videos.save(v);

        String jeton = tokenService.issue(commentateur, UUID.randomUUID(), "test").accessToken();
        tester = HttpGraphQlTester.create(WebTestClient.bindToServer()
                .baseUrl("http://localhost:" + port + "/graphql")
                .defaultHeader("Authorization", "Bearer " + jeton)
                .build());
    }

    @Test
    @DisplayName("La première page d'une vidéo sans commentaire se lit sans erreur")
    void premierePageVide() {
        // Échouait avant le correctif, sans qu'aucun commentaire n'existe : c'est la requête
        // elle-même que PostgreSQL refusait.
        List<?> items = tester.document(LIRE)
                .variable("id", video.getId()).variable("n", 10)
                .execute()
                .errors().verify()
                .path("video.comments.items").entityList(Object.class).get();

        assertThat(items).isEmpty();
    }

    @Test
    @DisplayName("L'auteur d'un commentaire est lisible")
    void auteurLisible() {
        commenter("Bravo !", null);

        String auteur = tester.document(LIRE)
                .variable("id", video.getId()).variable("n", 10)
                .execute()
                .errors().verify()
                .path("video.comments.items[0].author.username").entity(String.class).get();

        assertThat(auteur).isEqualTo(commentateur.getUsername());
    }

    @Test
    @DisplayName("Les pages se suivent grâce au curseur")
    void pageSuivante() {
        commenter("un", null);
        commenter("deux", null);
        commenter("trois", null);

        String curseur = tester.document(LIRE)
                .variable("id", video.getId()).variable("n", 2)
                .execute().errors().verify()
                .path("video.comments.nextCursor").entity(String.class).get();

        List<?> suite = tester.document(LIRE)
                .variable("id", video.getId()).variable("n", 2).variable("apres", curseur)
                .execute().errors().verify()
                .path("video.comments.items").entityList(Object.class).get();

        assertThat(curseur).isNotNull();
        assertThat(suite).hasSize(1);
    }

    @Test
    @DisplayName("Les réponses se lisent, auteur compris")
    void reponses() {
        String parent = commenter("Question ?", null);
        commenter("Réponse.", parent);

        String auteur = tester.document("""
                        query($id: ID!) {
                          video(id: $id) {
                            comments(first: 5) {
                              items { replies(first: 5) { items { content author { username } } } }
                            }
                          }
                        }
                        """)
                .variable("id", video.getId())
                .execute().errors().verify()
                .path("video.comments.items[0].replies.items[0].author.username")
                .entity(String.class).get();

        assertThat(auteur).isEqualTo(commentateur.getUsername());
    }

    @Test
    @DisplayName("Un commentaire se lit directement, avec ses réponses")
    void lectureDirecte() {
        String parent = commenter("Question ?", null);
        commenter("Réponse.", parent);

        String auteur = tester.document("""
                        query($id: ID!) {
                          comment(id: $id) { replies(first: 5) { items { author { username } } } }
                        }
                        """)
                .variable("id", parent)
                .execute().errors().verify()
                .path("comment.replies.items[0].author.username").entity(String.class).get();

        assertThat(auteur).isEqualTo(commentateur.getUsername());
    }

    @Test
    @DisplayName("Un commentaire d'une vidéo privée reste invisible pour un tiers")
    void commentaireDeVideoPrivee() {
        // Le point du test : sans vérification, comment(id) serait une porte dérobée vers
        // les commentaires de toute vidéo privée dont on connaîtrait l'identifiant.
        User proprietaire = TestUsers.active(users);
        Video privee = new Video();
        privee.setAuthor(proprietaire);
        privee.setOriginalKey("uploads/" + proprietaire.getId() + "/video/" + UUID.randomUUID());
        privee.setStatus(VideoStatus.PUBLISHED);
        privee.setVisibility(VideoVisibility.PRIVATE);
        privee.setPublishedAt(Instant.now());
        privee = videos.save(privee);

        Comment secret = new Comment();
        secret.setVideo(privee);
        secret.setUser(proprietaire);
        secret.setContent("Note privée");
        secret = commentRepository.save(secret);

        tester.document("query($id: ID!) { comment(id: $id) { content } }")
                .variable("id", secret.getId())
                .execute().errors().verify()
                .path("comment").valueIsNull();
    }

    @Test
    @DisplayName("Aimer une vidéo rend la vidéo, auteur compris")
    void likeVideo() {
        // La panne signalée depuis le téléphone : la vidéo renvoyée par la mutation portait
        // un auteur non chargé, que GraphQL lisait après la fermeture de la transaction.
        String auteur = tester.document("""
                        mutation($id: ID!) { likeVideo(id: $id) { likeCount author { username } } }
                        """)
                .variable("id", video.getId())
                .execute().errors().verify()
                .path("likeVideo.author.username").entity(String.class).get();

        assertThat(auteur).isEqualTo(video.getAuthor().getUsername());
    }

    @Test
    @DisplayName("Aimer un commentaire rend le commentaire, auteur compris")
    void likeComment() {
        String id = commenter("Bien vu", null);

        String auteur = tester.document("""
                        mutation($id: ID!) { likeComment(id: $id) { likeCount author { username } } }
                        """)
                .variable("id", id)
                .execute().errors().verify()
                .path("likeComment.author.username").entity(String.class).get();

        assertThat(auteur).isEqualTo(commentateur.getUsername());
    }

    private String commenter(String texte, String parentId) {
        return tester.document(COMMENTER)
                .variable("id", video.getId()).variable("texte", texte).variable("parent", parentId)
                .execute().errors().verify()
                .path("addComment.id").entity(String.class).get();
    }
}
