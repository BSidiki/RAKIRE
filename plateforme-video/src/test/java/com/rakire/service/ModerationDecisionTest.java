package com.rakire.service;

import com.rakire.domain.enums.ContentStatus;
import com.rakire.domain.enums.ModerationAction;
import com.rakire.domain.enums.ReportReason;
import com.rakire.domain.enums.ReportStatus;
import com.rakire.domain.enums.TargetType;
import com.rakire.domain.enums.UserRole;
import com.rakire.domain.enums.UserStatus;
import com.rakire.domain.enums.VideoStatus;
import com.rakire.domain.enums.VideoVisibility;
import com.rakire.domain.moderation.Report;
import com.rakire.domain.user.User;
import com.rakire.domain.video.Comment;
import com.rakire.domain.video.Video;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.CommentRepository;
import com.rakire.repository.ModerationResultRepository;
import com.rakire.repository.ReportRepository;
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
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Les décisions de modération.
 *
 * <p>Rien n'est effacé : un contenu est masqué ou retiré, jamais supprimé — les
 * signalements y font référence, et une décision contestée doit pouvoir être réexaminée
 * sur pièces.
 */
@SpringBootTest
@Import(PostgresTestcontainer.class)
class ModerationDecisionTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @Autowired
    ModerationService moderation;

    @Autowired
    InteractionService interactions;

    @Autowired
    ReportRepository reports;

    @Autowired
    ModerationResultRepository resultats;

    @Autowired
    VideoRepository videos;

    @Autowired
    CommentRepository comments;

    @Autowired
    UserRepository users;

    private User moderateur;
    private User auteur;

    @BeforeEach
    void setUp() {
        moderateur = TestUsers.active(users);
        // Le rôle est relu en base à chaque décision (règle 4.4) : il doit y figurer.
        moderateur.setRole(UserRole.MODERATOR);
        users.save(moderateur);
        auteur = TestUsers.active(users);
    }

    @Test
    @DisplayName("Retirer un contenu le sort de la circulation sans effacer la ligne")
    void retirerUneVideo() {
        Video video = publiee();
        Report signalement = signaler(TargetType.VIDEO, video.getId(), ReportReason.NUDITY);

        moderation.resoudre(moderateur.getId(), signalement.getId(),
                ModerationAction.REMOVE_CONTENT, "Contenu explicite");

        assertThat(videos.findById(video.getId()).orElseThrow().getStatus())
                .isEqualTo(VideoStatus.REMOVED);
    }

    @Test
    @DisplayName("Masquer un commentaire le rend invisible sans le détruire")
    void masquerUnCommentaire() {
        Video video = publiee();
        Comment commentaire = interactions.addComment(TestUsers.active(users).getId(),
                video.getId(), "Propos déplacés", null);
        Report signalement = signaler(TargetType.COMMENT, commentaire.getId(),
                ReportReason.HARASSMENT);

        moderation.resoudre(moderateur.getId(), signalement.getId(),
                ModerationAction.HIDE_CONTENT, null);

        assertThat(comments.findById(commentaire.getId()).orElseThrow().getStatus())
                .isEqualTo(ContentStatus.HIDDEN);
    }

    @Test
    @DisplayName("Suspendre vise l'auteur du contenu, pas le contenu")
    void suspendreLauteur() {
        Video video = publiee();
        Report signalement = signaler(TargetType.VIDEO, video.getId(), ReportReason.SCAM);

        moderation.resoudre(moderateur.getId(), signalement.getId(),
                ModerationAction.SUSPEND_USER, "Arnaque caractérisée");

        assertThat(users.findById(auteur.getId()).orElseThrow().getStatus())
                .isEqualTo(UserStatus.SUSPENDED);
    }

    @Test
    @DisplayName("Ne rien faire clôt le signalement sans toucher au contenu")
    void classerSansSuite() {
        // C'est le cas le plus important pour la rakiré : une taquinerie entre alliés
        // ressemble à du harcèlement sans en être.
        Video video = publiee();
        Report signalement = signaler(TargetType.VIDEO, video.getId(), ReportReason.HARASSMENT);

        Report tranche = moderation.resoudre(moderateur.getId(), signalement.getId(),
                ModerationAction.NO_ACTION, "Rakiré entre alliances reconnues");

        assertThat(tranche.getStatus()).isEqualTo(ReportStatus.REVIEWED_NO_ACTION);
        assertThat(videos.findById(video.getId()).orElseThrow().getStatus())
                .isEqualTo(VideoStatus.PUBLISHED);
    }

    @Test
    @DisplayName("La décision est consignée avec son auteur")
    void decisionTracee() {
        // L'historique doit dire qui a décidé quoi, pas seulement ce qu'il en est résulté.
        Video video = publiee();
        Report signalement = signaler(TargetType.VIDEO, video.getId(), ReportReason.SPAM);

        Report tranche = moderation.resoudre(moderateur.getId(), signalement.getId(),
                ModerationAction.HIDE_CONTENT, "Publicité");

        assertThat(tranche.getReviewedBy()).isEqualTo(moderateur.getId());
        assertThat(tranche.getReviewedAt()).isNotNull();
        assertThat(resultats.findByTargetTypeAndTargetIdOrderByCreatedAtDesc(
                TargetType.VIDEO, video.getId()))
                .anySatisfy(r -> assertThat(r.getProvider()).isEqualTo("human"));
    }

    @Test
    @DisplayName("Trancher une fois clôt tous les signalements de la même cible")
    void clotureGroupee() {
        // Un contenu signalé par vingt personnes ne demande pas vingt décisions.
        Video video = publiee();
        Report premier = signaler(TargetType.VIDEO, video.getId(), ReportReason.SPAM);
        signaler(TargetType.VIDEO, video.getId(), ReportReason.HARASSMENT);
        signaler(TargetType.VIDEO, video.getId(), ReportReason.HATE);

        moderation.resoudre(moderateur.getId(), premier.getId(),
                ModerationAction.REMOVE_CONTENT, null);

        assertThat(moderation.file(null, 50).items())
                .noneSatisfy(r -> assertThat(r.getTargetId()).isEqualTo(video.getId()));
    }

    @Test
    @DisplayName("Un signalement déjà traité ne se retranche pas")
    void pasDeSecondeDecision() {
        Video video = publiee();
        Report signalement = signaler(TargetType.VIDEO, video.getId(), ReportReason.SPAM);
        moderation.resoudre(moderateur.getId(), signalement.getId(),
                ModerationAction.NO_ACTION, null);

        // Avec une note : c'est le second passage qui doit être refusé, pas son absence.
        assertThatThrownBy(() -> moderation.resoudre(moderateur.getId(), signalement.getId(),
                ModerationAction.BAN_USER, "Récidive"))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.VALIDATION);
    }

    @Test
    @DisplayName("Un signalement inconnu est refusé")
    void signalementInconnu() {
        assertThatThrownBy(() -> moderation.resoudre(moderateur.getId(), UUID.randomUUID(),
                ModerationAction.NO_ACTION, null))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    // ------------------------------------------------------------------

    private Report signaler(TargetType type, UUID cible, ReportReason motif) {
        User lanceur = TestUsers.active(users);
        moderation.signaler(lanceur.getId(), type, cible, motif, null);
        return reports.findAll().stream()
                .filter(r -> r.getTargetId().equals(cible))
                .filter(r -> r.getStatus() == ReportStatus.PENDING)
                .filter(r -> r.getReporterId().equals(lanceur.getId()))
                .findFirst().orElseThrow();
    }

    private Video publiee() {
        Video v = new Video();
        v.setAuthor(auteur);
        v.setOriginalKey("uploads/" + auteur.getId() + "/video/" + UUID.randomUUID());
        v.setStatus(VideoStatus.PUBLISHED);
        v.setVisibility(VideoVisibility.PUBLIC);
        v.setPublishedAt(java.time.Instant.now());
        return videos.save(v);
    }
}
