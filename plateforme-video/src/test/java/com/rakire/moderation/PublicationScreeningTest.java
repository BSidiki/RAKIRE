package com.rakire.moderation;

import com.rakire.domain.enums.ContentStatus;
import com.rakire.domain.enums.ModerationDecision;
import com.rakire.domain.enums.ReportReason;
import com.rakire.domain.enums.ReportStatus;
import com.rakire.domain.enums.TargetType;
import com.rakire.domain.enums.VideoStatus;
import com.rakire.domain.enums.VideoVisibility;
import com.rakire.domain.moderation.Report;
import com.rakire.domain.user.User;
import com.rakire.domain.video.Comment;
import com.rakire.domain.video.Video;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * L'analyse à la publication (R42) : un contenu inquiétant entre dans la file sans attendre
 * qu'on le signale, et rien n'est jamais bloqué automatiquement.
 *
 * <p>L'analyseur est remplacé : seule compte ici la façon dont son avis est traité.
 */
@SpringBootTest(properties = "app.moderation.screen-on-publish=true")
@Import(PostgresTestcontainer.class)
class PublicationScreeningTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @MockitoBean
    ContentModerator analyseur;

    @Autowired
    ModerationScreeningSteps etapes;

    @Autowired
    CommentRepository comments;

    @Autowired
    VideoRepository videos;

    @Autowired
    UserRepository users;

    @Autowired
    ReportRepository reports;

    @Autowired
    ModerationResultRepository resultats;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    com.rakire.service.ModerationService moderation;

    private User auteur;
    private Video video;

    @BeforeEach
    void setUp() {
        // Par défaut, rien d'inquiétant : les contenus des autres tests passent sans bruit.
        when(analyseur.analyser(anyString()))
                .thenReturn(Optional.of(new ContentModerator.Avis(ModerationDecision.ALLOW, null)));
        auteur = TestUsers.active(users);
        video = video(VideoVisibility.PUBLIC, null);
    }

    @Test
    @DisplayName("Un commentaire inquiétant entre dans la file, sans auteur, et reste en ligne")
    void commentaireInquietant() {
        avis("tu es un moins que rien", ModerationDecision.REVIEW, "harassment");
        Comment c = commentaire("tu es un moins que rien");

        traiterJusqua(() -> automatiquePour(c.getId()).isPresent());

        Report r = automatiquePour(c.getId()).orElseThrow();
        assertThat(r.getReason()).isEqualTo(ReportReason.HARASSMENT);
        assertThat(r.getReporterId()).as("personne ne l'a signalé").isNull();
        assertThat(comments.findById(c.getId()).orElseThrow().getStatus())
                .as("règle 4.6 : l'analyse ne bloque rien")
                .isEqualTo(ContentStatus.VISIBLE);
    }

    @Test
    @DisplayName("Un contenu sexuel impliquant un mineur passe en tête : mise en danger d'un enfant")
    void mineur() {
        avis("texte grave", ModerationDecision.BLOCK, "sexual/minors");
        Comment c = commentaire("texte grave");

        traiterJusqua(() -> automatiquePour(c.getId()).isPresent());

        assertThat(automatiquePour(c.getId()).orElseThrow().getReason())
                .isEqualTo(ReportReason.CHILD_SAFETY);
    }

    @Test
    @DisplayName("Un avis favorable est consigné, sans signalement")
    void favorable() {
        Comment c = commentaire("bravo pour la vidéo " + UUID.randomUUID());

        traiterJusqua(() -> analyse(TargetType.COMMENT, c.getId()));

        assertThat(automatiquePour(c.getId())).isEmpty();
    }

    @Test
    @DisplayName("Fournisseur muet : rien n'est consigné, le contenu sera repris plus tard")
    void fournisseurMuet() {
        String texte = "muet " + UUID.randomUUID();
        when(analyseur.analyser(texte)).thenReturn(Optional.empty());
        Comment c = commentaire(texte);

        for (int i = 0; i < 20; i++) etapes.analyserLesPublications();
        assertThat(analyse(TargetType.COMMENT, c.getId())).isFalse();

        avis(texte, ModerationDecision.ALLOW, null);
        traiterJusqua(() -> analyse(TargetType.COMMENT, c.getId()));
    }

    @Test
    @DisplayName("Un commentaire hors de la fenêtre n'est plus analysé à la publication")
    void horsFenetre() {
        Comment c = commentaire("ancien " + UUID.randomUUID());
        jdbc.update("update comments set created_at = ? where id = ?",
                java.sql.Timestamp.from(Instant.now().minusSeconds(3 * 24 * 3600)), c.getId());

        for (int i = 0; i < 20; i++) etapes.analyserLesPublications();

        assertThat(analyse(TargetType.COMMENT, c.getId())).isFalse();
    }

    @Test
    @DisplayName("Une vidéo : la légende d'abord, la transcription ensuite, en deux passages")
    void videoEnDeuxPassages() {
        Video v = video(VideoVisibility.PUBLIC, "légende tranquille " + UUID.randomUUID());
        traiterJusqua(() -> fournisseur(v.getId(), ModerationScreeningSteps.LEGENDE));
        assertThat(fournisseur(v.getId(), ModerationScreeningSteps.TRANSCRIPTION)).isFalse();

        avis("paroles violentes", ModerationDecision.REVIEW, "violence");
        v.setTranscript("paroles violentes");
        videos.save(v);
        traiterJusqua(() -> automatiquePour(v.getId()).isPresent());

        assertThat(automatiquePour(v.getId()).orElseThrow().getReason())
                .isEqualTo(ReportReason.VIOLENCE);
    }

    @Test
    @DisplayName("Une vidéo privée n'est jamais transmise au fournisseur")
    void videoPrivee() {
        Video v = video(VideoVisibility.PRIVATE, "privée " + UUID.randomUUID());
        for (int i = 0; i < 20; i++) etapes.analyserLesPublications();
        assertThat(analyse(TargetType.VIDEO, v.getId())).isFalse();
    }

    @Test
    @DisplayName("Un seul signalement automatique par contenu tant qu'il attend")
    void pasDeDoublon() {
        avis("répété", ModerationDecision.REVIEW, "hate");
        Comment c = commentaire("répété");
        traiterJusqua(() -> automatiquePour(c.getId()).isPresent());

        // Un second avis inquiétant sur le même contenu — la transcription d'une vidéo après
        // sa légende, par exemple — ne double pas le signalement qui attend déjà.
        moderation.signalerAutomatiquement(TargetType.COMMENT, c.getId(), ReportReason.HATE, "hate");
        long automatiques = reports.findAll().stream()
                .filter(r -> r.getTargetId().equals(c.getId()) && r.getReporterId() == null)
                .count();
        assertThat(automatiques).isEqualTo(1);
    }

    @Test
    @DisplayName("Correspondance des catégories et des motifs")
    void motifs() {
        assertThat(ModerationScreeningSteps.motifPour("sexual/minors")).isEqualTo(ReportReason.CHILD_SAFETY);
        assertThat(ModerationScreeningSteps.motifPour("sexual")).isEqualTo(ReportReason.NUDITY);
        assertThat(ModerationScreeningSteps.motifPour("harassment/threatening")).isEqualTo(ReportReason.HARASSMENT);
        assertThat(ModerationScreeningSteps.motifPour("hate")).isEqualTo(ReportReason.HATE);
        assertThat(ModerationScreeningSteps.motifPour("self-harm/intent")).isEqualTo(ReportReason.VIOLENCE);
        assertThat(ModerationScreeningSteps.motifPour("inconnue")).isEqualTo(ReportReason.OTHER);
        assertThat(ModerationScreeningSteps.motifPour(null)).isEqualTo(ReportReason.OTHER);
    }

    // ------------------------------------------------------------------

    /**
     * Les autres classes de test partagent la base : des contenus plus anciens passent
     * d'abord, par lots bornés. On traite jusqu'à ce que le nôtre soit vu.
     */
    private void traiterJusqua(BooleanSupplier fait) {
        for (int i = 0; i < 60 && !fait.getAsBoolean(); i++) {
            etapes.analyserLesPublications();
        }
        assertThat(fait.getAsBoolean()).as("le contenu aurait dû être analysé").isTrue();
    }

    private void avis(String texte, ModerationDecision decision, String categorie) {
        when(analyseur.analyser(texte))
                .thenReturn(Optional.of(new ContentModerator.Avis(decision, categorie)));
    }

    private Optional<Report> automatiquePour(UUID cible) {
        return reports.findAll().stream()
                .filter(r -> r.getTargetId().equals(cible))
                .filter(r -> r.getReporterId() == null)
                .filter(r -> r.getStatus() == ReportStatus.PENDING)
                .findFirst();
    }

    private boolean analyse(TargetType type, UUID cible) {
        return resultats.findAll().stream()
                .anyMatch(m -> m.getTargetType() == type && m.getTargetId().equals(cible));
    }

    private boolean fournisseur(UUID cible, String fournisseur) {
        return resultats.findAll().stream()
                .anyMatch(m -> m.getTargetId().equals(cible) && m.getProvider().equals(fournisseur));
    }

    private Comment commentaire(String texte) {
        Comment c = new Comment();
        c.setVideo(video);
        c.setUser(auteur);
        c.setContent(texte);
        return comments.save(c);
    }

    private Video video(VideoVisibility visibilite, String legende) {
        Video v = new Video();
        v.setAuthor(auteur);
        v.setOriginalKey("uploads/" + auteur.getId() + "/video/" + UUID.randomUUID());
        v.setStatus(VideoStatus.PUBLISHED);
        v.setVisibility(visibilite);
        v.setCaption(legende);
        v.setPublishedAt(Instant.now());
        return videos.save(v);
    }
}
