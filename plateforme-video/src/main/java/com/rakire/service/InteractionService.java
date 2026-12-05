package com.rakire.service;

import com.rakire.domain.enums.ContentStatus;
import com.rakire.domain.enums.NotificationType;
import com.rakire.domain.enums.TargetType;
import com.rakire.domain.user.User;
import com.rakire.domain.video.Comment;
import com.rakire.domain.video.CommentLikeId;
import com.rakire.domain.video.Video;
import com.rakire.domain.video.VideoLikeId;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.CommentLikeRepository;
import com.rakire.repository.CommentRepository;
import com.rakire.repository.UserBlockRepository;
import com.rakire.repository.UserRepository;
import com.rakire.repository.VideoLikeRepository;
import com.rakire.repository.VideoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Likes, commentaires et partages.
 *
 * <p>Toutes ces opérations sont <strong>idempotentes</strong> : sur une connexion lente,
 * l'utilisateur ne voit pas le retour tout de suite et appuie une seconde fois. Un
 * compteur qui bougerait deux fois serait faux durablement, puisqu'il est dénormalisé.
 */
@Service
public class InteractionService {

    private final VideoRepository videos;
    private final VideoLikeRepository videoLikes;
    private final CommentRepository comments;
    private final CommentLikeRepository commentLikes;
    private final UserRepository users;
    private final UserBlockRepository blocks;
    private final Clock clock;
    private final NotificationService notifications;

    public InteractionService(VideoRepository videos, VideoLikeRepository videoLikes,
                              CommentRepository comments, CommentLikeRepository commentLikes,
                              UserRepository users, UserBlockRepository blocks, Clock clock,
                              NotificationService notifications) {
        this.videos = videos;
        this.videoLikes = videoLikes;
        this.comments = comments;
        this.commentLikes = commentLikes;
        this.users = users;
        this.blocks = blocks;
        this.clock = clock;
        this.notifications = notifications;
    }

    @Transactional
    public Video like(UUID moi, UUID videoId) {
        Video video = lisible(moi, videoId);
        if (videoLikes.insertIfAbsent(moi, videoId, Instant.now(clock)) > 0) {
            videos.addLikeCount(videoId, 1);
            // Sur le like réellement créé : aimer, retirer, ré-aimer ne doit pas
            // bombarder l'auteur.
            notifications.notifierUnLike(video.getAuthor().getId(), moi, videoId);
        }
        return recharger(videoId);
    }

    @Transactional
    public Video unlike(UUID moi, UUID videoId) {
        if (videoLikes.deleteLink(moi, videoId) > 0) {
            videos.addLikeCount(videoId, -1);
        }
        return recharger(videoId);
    }

    /**
     * Compte un partage et renvoie le lien public.
     *
     * <p>Non idempotent à dessein : partager deux fois est bien deux partages. Le compteur
     * alimente le classement, et il n'y a pas de notion de « partage annulé ».
     */
    @Transactional
    public String share(UUID moi, UUID videoId, String baseUrl) {
        Video video = lisible(moi, videoId);
        videos.incrementShareCount(videoId);
        return baseUrl + "/v/" + video.getId();
    }

    @Transactional
    public Comment addComment(UUID moi, UUID videoId, String contenu, UUID parentId) {
        Video video = lisible(moi, videoId);

        String texte = contenu == null ? "" : contenu.trim();
        if (texte.isEmpty() || texte.length() > 500) {
            throw new ApiException(ErrorCode.VALIDATION,
                    "Un commentaire doit faire entre 1 et 500 caractères");
        }
        // L'auteur de la vidéo peut avoir bloqué le commentateur, ou l'inverse.
        if (!blocks.findBlockedEitherWayAmong(moi, List.of(video.getAuthor().getId())).isEmpty()) {
            throw new ApiException(ErrorCode.USER_BLOCKED, "Vous ne pouvez pas commenter cette vidéo");
        }

        User auteur = users.findById(moi)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Ce compte est introuvable"));

        Comment commentaire = new Comment();
        commentaire.setVideo(video);
        commentaire.setUser(auteur);
        commentaire.setContent(texte);

        if (parentId != null) {
            Comment parent = comments.findById(parentId)
                    .filter(c -> c.getVideo().getId().equals(videoId))
                    .filter(c -> c.getStatus() == ContentStatus.VISIBLE)
                    .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Commentaire introuvable"));
            if (parent.getParent() != null) {
                // Deux niveaux suffisent : au-delà, le fil devient illisible sur un écran
                // de téléphone. Une réponse à une réponse se rattache au commentaire racine.
                parent = parent.getParent();
            }
            commentaire.setParent(parent);
        }

        comments.save(commentaire);

        // Les destinataires sont relevés AVANT la mise à jour du compteur : celle-ci est
        // annotée clearAutomatically, donc elle vide le contexte de persistance et détache
        // les entités chargées ici. Lire parent.getUser() après coup lève une
        // LazyInitializationException, et seulement sur une réponse — le cas le moins
        // souvent emprunté.
        UUID auteurDuParent = commentaire.getParent() == null
                ? null
                : commentaire.getParent().getUser().getId();
        // Le commentaire racine, qui n'est pas toujours celui demandé : une réponse à une
        // réponse a été rattachée plus haut.
        UUID racineId = commentaire.getParent() == null ? null : commentaire.getParent().getId();
        UUID auteurDeLaVideo = video.getAuthor().getId();

        videos.addCommentCount(videoId, 1);
        notifierDuCommentaire(moi, auteurDeLaVideo, auteurDuParent, racineId, videoId, texte);
        return commentaire;
    }

    /**
     * Prévient l'auteur de la vidéo, et l'auteur du commentaire parent s'il y en a un.
     *
     * <p>Une réponse ne produit qu'une notification par destinataire : lorsque l'auteur de
     * la vidéo est aussi celui du commentaire parent, il recevrait sinon deux fois le même
     * événement à quelques millisecondes d'intervalle.
     *
     * <p>Ne reçoit que des identifiants, pas des entités : à ce stade le contexte de
     * persistance a été vidé et toute navigation paresseuse échouerait.
     */
    private void notifierDuCommentaire(UUID moi, UUID auteurDeLaVideo, UUID auteurDuParent,
                                       UUID racineId, UUID videoId, String texte) {
        Map<String, Object> apercu = Map.of("extrait", extrait(texte));

        if (auteurDuParent != null) {
            notifications.notifier(auteurDuParent, moi, NotificationType.REPLY,
                    TargetType.COMMENT, racineId, apercu);
        }
        if (!auteurDeLaVideo.equals(auteurDuParent)) {
            notifications.notifier(auteurDeLaVideo, moi, NotificationType.COMMENT,
                    TargetType.VIDEO, videoId, apercu);
        }
    }

    /** Aperçu court : la notification tient sur une ligne, pas le commentaire entier. */
    private static String extrait(String texte) {
        return texte.length() <= 80 ? texte : texte.substring(0, 79) + "…";
    }

    /**
     * Masque le commentaire sans effacer la ligne : les signalements y font référence, et
     * les réponses resteraient orphelines.
     */
    @Transactional
    public boolean deleteComment(UUID moi, UUID commentId) {
        Comment commentaire = comments.findById(commentId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Commentaire introuvable"));

        boolean sien = commentaire.getUser().getId().equals(moi);
        boolean saVideo = commentaire.getVideo().getAuthor().getId().equals(moi);
        if (!sien && !saVideo) {
            // L'auteur de la vidéo modère aussi les commentaires qu'elle reçoit.
            throw new ApiException(ErrorCode.NOT_FOUND, "Commentaire introuvable");
        }
        if (commentaire.getStatus() != ContentStatus.VISIBLE) {
            return true;   // déjà masqué : ne pas décrémenter deux fois
        }

        commentaire.setStatus(ContentStatus.HIDDEN);
        long reponses = commentaire.getParent() == null
                ? comments.countReplies(commentId, ContentStatus.VISIBLE)
                : 0;
        videos.addCommentCount(commentaire.getVideo().getId(), (int) -(1 + reponses));
        return true;
    }

    @Transactional
    public Comment likeComment(UUID moi, UUID commentId) {
        Comment commentaire = comments.findById(commentId)
                .filter(c -> c.getStatus() == ContentStatus.VISIBLE)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Commentaire introuvable"));

        if (commentLikes.insertIfAbsent(commentId, moi, Instant.now(clock)) > 0) {
            comments.addLikeCount(commentId, 1);
        }
        return comments.findById(commentId).orElseThrow();
    }

    /** Vidéo lisible par ce lecteur, sinon indiscernable d'une vidéo inexistante. */
    private Video lisible(UUID moi, UUID videoId) {
        return videos.findById(videoId)
                .filter(v -> v.getStatus() == com.rakire.domain.enums.VideoStatus.PUBLISHED)
                .filter(v -> v.getVisibility() != com.rakire.domain.enums.VideoVisibility.PRIVATE
                        || v.getAuthor().getId().equals(moi))
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Cette vidéo est introuvable"));
    }

    private Video recharger(UUID videoId) {
        return videos.findById(videoId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Cette vidéo est introuvable"));
    }
}
