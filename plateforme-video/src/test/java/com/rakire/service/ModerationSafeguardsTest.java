package com.rakire.service;

import com.rakire.domain.enums.ModerationAction;
import com.rakire.domain.enums.ReportReason;
import com.rakire.domain.enums.ReportStatus;
import com.rakire.domain.enums.TargetType;
import com.rakire.domain.enums.UserRole;
import com.rakire.domain.enums.UserStatus;
import com.rakire.domain.moderation.Report;
import com.rakire.domain.user.User;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.ReportRepository;
import com.rakire.repository.UserRepository;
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


import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Les garde-fous d'une décision de modération.
 *
 * <p>Un jeton reste valide quinze minutes : sans relecture en base, un modérateur suspendu
 * ou rétrogradé pourrait encore sanctionner pendant ce temps (règle 4.4). Et une sanction
 * qui vise une personne se motive.
 */
@SpringBootTest
@Import(PostgresTestcontainer.class)
class ModerationSafeguardsTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @Autowired
    ModerationService moderation;

    @Autowired
    ReportRepository reports;

    @Autowired
    UserRepository users;

    private User moderateur;
    private User vise;

    @BeforeEach
    void setUp() {
        moderateur = TestUsers.active(users);
        moderateur.setRole(UserRole.MODERATOR);
        users.save(moderateur);
        vise = TestUsers.active(users);
    }

    @Test
    @DisplayName("Un modérateur rétrogradé ne tranche plus, même avec un jeton encore valide")
    void roleRetire() {
        Report r = signalerLeCompte();
        moderateur.setRole(UserRole.USER);
        users.save(moderateur);

        assertCode(() -> moderation.resoudre(moderateur.getId(), r.getId(),
                ModerationAction.NO_ACTION, null), ErrorCode.FORBIDDEN);
    }

    @Test
    @DisplayName("Un modérateur suspendu ne tranche plus")
    void moderateurSuspendu() {
        Report r = signalerLeCompte();
        moderateur.setStatus(UserStatus.SUSPENDED);
        users.save(moderateur);

        assertCode(() -> moderation.resoudre(moderateur.getId(), r.getId(),
                ModerationAction.NO_ACTION, null), ErrorCode.FORBIDDEN);
    }

    @Test
    @DisplayName("Suspendre ou bannir sans note est refusé, et rien n'est appliqué")
    void noteObligatoire() {
        Report r = signalerLeCompte();

        assertCode(() -> moderation.resoudre(moderateur.getId(), r.getId(),
                ModerationAction.SUSPEND_USER, "   "), ErrorCode.VALIDATION);
        assertCode(() -> moderation.resoudre(moderateur.getId(), r.getId(),
                ModerationAction.BAN_USER, null), ErrorCode.VALIDATION);

        assertThat(users.findById(vise.getId()).orElseThrow().getStatus())
                .isEqualTo(UserStatus.ACTIVE);
        assertThat(reports.findById(r.getId()).orElseThrow().getStatus())
                .isEqualTo(ReportStatus.PENDING);
    }

    @Test
    @DisplayName("Avec une note, la suspension s'applique")
    void avecNote() {
        Report r = signalerLeCompte();
        moderation.resoudre(moderateur.getId(), r.getId(), ModerationAction.SUSPEND_USER,
                "Harcèlement répété hors duel");

        assertThat(users.findById(vise.getId()).orElseThrow().getStatus())
                .isEqualTo(UserStatus.SUSPENDED);
    }

    @Test
    @DisplayName("Masquer un contenu se fait sans note")
    void masquerSansNote() {
        Report r = signalerLeCompte();
        moderation.resoudre(moderateur.getId(), r.getId(), ModerationAction.NO_ACTION, null);
        assertThat(reports.findById(r.getId()).orElseThrow().getStatus())
                .isEqualTo(ReportStatus.REVIEWED_NO_ACTION);
    }

    private Report signalerLeCompte() {
        User lanceur = TestUsers.active(users);
        moderation.signaler(lanceur.getId(), TargetType.USER, vise.getId(),
                ReportReason.HARASSMENT, null);
        return reports.findAll().stream()
                .filter(x -> x.getTargetId().equals(vise.getId()))
                .filter(x -> x.getReporterId().equals(lanceur.getId()))
                .findFirst().orElseThrow();
    }

    private static void assertCode(Runnable action, ErrorCode attendu) {
        assertThatThrownBy(action::run)
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(attendu);
    }

}
