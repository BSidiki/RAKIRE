package com.rakire.graphql;

import com.rakire.domain.enums.ReportReason;
import com.rakire.domain.enums.TargetType;
import com.rakire.domain.enums.VideoStatus;
import com.rakire.domain.enums.VideoVisibility;
import com.rakire.domain.moderation.Report;
import com.rakire.domain.user.User;
import com.rakire.domain.video.Video;
import com.rakire.repository.ReportRepository;
import com.rakire.repository.UserRepository;
import com.rakire.repository.VideoRepository;
import com.rakire.service.ModerationService;
import com.rakire.support.PostgresTestcontainer;
import com.rakire.support.TestSecrets;
import com.rakire.support.TestUsers;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Le modérateur voit ce qui a été signalé, et l'aperçu se charge par lots.
 */
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@Import(PostgresTestcontainer.class)
class ReportPreviewTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @Autowired
    ReportPreviewController apercus;

    @Autowired
    ModerationService moderation;

    @Autowired
    ReportRepository reports;

    @Autowired
    VideoRepository videos;

    @Autowired
    UserRepository users;

    @Autowired
    EntityManagerFactory entityManagerFactory;

    @Test
    @DisplayName("Une vidéo déjà masquée reste visible du modérateur, avec son auteur")
    void videoMasquee() {
        User auteur = TestUsers.active(users);
        Video v = video(auteur, VideoStatus.REJECTED);
        Report r = signaler(TargetType.VIDEO, v.getId());

        ReportPreviewController.ReportPreview p = apercus.preview(List.of(r)).get(r);

        assertThat(p.exists()).isTrue();
        assertThat(p.video().getId()).isEqualTo(v.getId());
        assertThat(p.author().getId()).isEqualTo(auteur.getId());
        assertThat(p.status()).isEqualTo("REJECTED");
    }

    @Test
    @DisplayName("Un compte signalé montre sa biographie et son statut")
    void compte() {
        User vise = TestUsers.active(users);
        vise.setBio("taquin de naissance");
        users.save(vise);
        Report r = signaler(TargetType.USER, vise.getId());

        ReportPreviewController.ReportPreview p = apercus.preview(List.of(r)).get(r);

        assertThat(p.text()).isEqualTo("taquin de naissance");
        assertThat(p.author().getId()).isEqualTo(vise.getId());
        assertThat(p.status()).isEqualTo("ACTIVE");
    }

    @Test
    @DisplayName("Un contenu disparu depuis le signalement est dit tel")
    void disparu() {
        Report r = signaler(TargetType.COMMENT, UUID.randomUUID());
        assertThat(apercus.preview(List.of(r)).get(r).exists()).isFalse();
    }

    @Test
    @DisplayName("Le nombre de requêtes ne croît pas avec le nombre de signalements")
    void parLots() {
        List<Report> deux = signalementsDeVideos(2);
        List<Report> dix = signalementsDeVideos(10);
        apercus.preview(deux); // préchauffage

        long pourDeux = requetes(deux);
        long pourDix = requetes(dix);

        assertThat(pourDix)
                .as("cinq fois plus de signalements doivent coûter autant de requêtes (R6)")
                .isEqualTo(pourDeux);
    }

    // ------------------------------------------------------------------

    private long requetes(List<Report> lot) {
        Statistics stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        stats.clear();
        Map<Report, ReportPreviewController.ReportPreview> r = apercus.preview(lot);
        assertThat(r).hasSize(lot.size());
        return stats.getPrepareStatementCount();
    }

    private List<Report> signalementsDeVideos(int n) {
        List<Report> lot = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            lot.add(signaler(TargetType.VIDEO,
                    video(TestUsers.active(users), VideoStatus.PUBLISHED).getId()));
        }
        return lot;
    }

    private Report signaler(TargetType type, UUID cible) {
        User lanceur = TestUsers.active(users);
        moderation.signaler(lanceur.getId(), type, cible, ReportReason.SPAM, null);
        return reports.findAll().stream()
                .filter(x -> x.getTargetId().equals(cible))
                .filter(x -> x.getReporterId().equals(lanceur.getId()))
                .findFirst().orElseThrow();
    }

    private Video video(User auteur, VideoStatus statut) {
        Video v = new Video();
        v.setAuthor(auteur);
        v.setOriginalKey("uploads/" + auteur.getId() + "/video/" + UUID.randomUUID());
        v.setStatus(statut);
        v.setVisibility(VideoVisibility.PUBLIC);
        return videos.save(v);
    }

}
