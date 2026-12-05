package com.rakire.graphql;

import com.rakire.domain.enums.ContentStatus;
import com.rakire.domain.video.Comment;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.CommentRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import com.rakire.service.VideoService;
import org.springframework.stereotype.Controller;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

/**
 * Champs des types Comment et Video liés aux commentaires.
 *
 * <p>Les commentaires masqués ne sont jamais renvoyés : ils existent encore en base, parce
 * que signalements et réponses y font référence, mais n'ont plus à être lus.
 */
@Controller
public class CommentFieldsController {

    private static final int MAX_PAGE = 50;

    private final CommentRepository comments;
    private final VideoService videos;

    public CommentFieldsController(CommentRepository comments, VideoService videos) {
        this.comments = comments;
        this.videos = videos;
    }

    /**
     * Un commentaire, lisible seulement si sa vidéo l'est pour ce visiteur.
     *
     * <p>Sans cette vérification, cette requête deviendrait une porte dérobée : les
     * commentaires d'une vidéo privée ou réservée aux abonnés seraient lisibles par
     * quiconque connaît leur identifiant. La règle est celle de {@code video(id)}, réutilisée
     * telle quelle ; la réponse est {@code null}, indiscernable d'un identifiant inexistant.
     */
    @QueryMapping
    public Comment comment(@Argument String id, @AuthenticationPrincipal Jwt jwt) {
        UUID commentId;
        try {
            commentId = UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            return null;
        }
        UUID lecteur = jwt == null ? null : UUID.fromString(jwt.getSubject());
        return comments.findByIdAndStatus(commentId, ContentStatus.VISIBLE)
                .filter(c -> videos.lisiblePar(lecteur, c.getVideo().getId()) != null)
                .orElse(null);
    }

    @SchemaMapping(typeName = "Comment", field = "videoId")
    public String videoId(Comment comment) {
        return comment.getVideo().getId().toString();
    }

    @SchemaMapping(typeName = "Comment", field = "parentId")
    public String parentId(Comment comment) {
        return comment.getParent() == null ? null : comment.getParent().getId().toString();
    }


    /** Commentaires de premier niveau d'une vidéo, du plus récent au plus ancien. */
    @SchemaMapping(typeName = "Video", field = "comments")
    public CommentPage comments(com.rakire.domain.video.Video video,
                                @Argument Integer first, @Argument String after) {
        Curseur curseur = Curseur.lire(after);
        int taille = taille(first);

        PageRequest page = PageRequest.of(0, taille + 1);
        List<Comment> trouves = curseur.date() == null
                ? comments.findTopLevelFirst(video.getId(), ContentStatus.VISIBLE, page)
                : comments.findTopLevelAfter(video.getId(), ContentStatus.VISIBLE,
                        curseur.date(), curseur.id(), page);
        return page(trouves, taille);
    }

    /** Réponses à un commentaire, dans l'ordre chronologique : on lit un fil. */
    @SchemaMapping(typeName = "Comment", field = "replies")
    public CommentPage replies(Comment comment, @Argument Integer first, @Argument String after) {
        if (comment.getParent() != null) {
            return CommentPage.vide();   // deux niveaux seulement
        }
        Curseur curseur = Curseur.lire(after);
        int taille = taille(first);

        PageRequest page = PageRequest.of(0, taille + 1);
        List<Comment> trouves = curseur.date() == null
                ? comments.findRepliesFirst(comment.getId(), ContentStatus.VISIBLE, page)
                : comments.findRepliesAfter(comment.getId(), ContentStatus.VISIBLE,
                        curseur.date(), curseur.id(), page);
        return page(trouves, taille);
    }

    private record Curseur(Instant date, UUID id) {
        static Curseur lire(String after) {
            if (after == null) {
                return new Curseur(null, null);
            }
            String[] parties = Cursors.decode(after, 2);
            return new Curseur(Instant.parse(parties[0]), UUID.fromString(parties[1]));
        }
    }

    /** Une ligne de plus est demandée pour savoir s'il reste une page, sans COUNT séparé. */
    private static CommentPage page(List<Comment> trouves, int taille) {
        boolean encore = trouves.size() > taille;
        List<Comment> items = encore ? trouves.subList(0, taille) : trouves;
        Function<Comment, String> curseurDe =
                c -> Cursors.encode(c.getCreatedAt(), c.getId());
        String suivant = items.isEmpty() ? null : curseurDe.apply(items.get(items.size() - 1));
        return new CommentPage(List.copyOf(items), encore ? suivant : null, encore);
    }

    private static int taille(Integer first) {
        if (first == null) {
            return 20;
        }
        if (first <= 0) {
            throw new ApiException(ErrorCode.VALIDATION, "Le nombre d'éléments demandé doit être positif");
        }
        return Math.min(first, MAX_PAGE);
    }
}
