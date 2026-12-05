package com.rakire.service;

import com.rakire.domain.enums.ReportReason;
import com.rakire.domain.enums.TargetType;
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

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Le signalement et l'ordre de la file. */
@SpringBootTest
@Import(PostgresTestcontainer.class)
class ModerationReportTest {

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

    private User signaleur;

    @BeforeEach
    void setUp() {
        signaleur = TestUsers.active(users);
    }

    @Test
    @DisplayName("Un signalement est enregistré et entre dans la file")
    void signalementEnregistre() {
        UUID cible = UUID.randomUUID();

        assertThat(moderation.signaler(signaleur.getId(), TargetType.VIDEO, cible,
                ReportReason.SPAM, "Publicité déguisée")).isTrue();

        assertThat(idsDeLaFile()).contains(idDuSignalement(cible));
    }

    @Test
    @DisplayName("Signaler deux fois la même chose ne compte qu'une fois")
    void signalementIdempotent() {
        // Sans ce garde-fou, signaler en boucle ferait remonter n'importe quoi en tête de
        // file : le signalement deviendrait une arme.
        UUID cible = UUID.randomUUID();

        moderation.signaler(signaleur.getId(), TargetType.VIDEO, cible, ReportReason.SPAM, null);
        moderation.signaler(signaleur.getId(), TargetType.VIDEO, cible, ReportReason.SPAM, null);

        assertThat(reports.countByTargetTypeAndTargetId(TargetType.VIDEO, cible)).isEqualTo(1);
    }

    @Test
    @DisplayName("Deux personnes différentes comptent deux signalements")
    void deuxSignaleurs() {
        UUID cible = UUID.randomUUID();
        User autre = TestUsers.active(users);

        moderation.signaler(signaleur.getId(), TargetType.VIDEO, cible, ReportReason.SPAM, null);
        moderation.signaler(autre.getId(), TargetType.VIDEO, cible, ReportReason.HARASSMENT, null);

        assertThat(reports.countByTargetTypeAndTargetId(TargetType.VIDEO, cible)).isEqualTo(2);
    }

    @Test
    @DisplayName("La protection de l'enfance passe devant, quelle que soit l'ancienneté")
    void enfanceEnPremier() {
        // C'est une règle (4.6), pas une préférence d'affichage.
        UUID ancienne = UUID.randomUUID();
        UUID recente = UUID.randomUUID();
        moderation.signaler(signaleur.getId(), TargetType.VIDEO, ancienne, ReportReason.SPAM, null);
        moderation.signaler(TestUsers.active(users).getId(), TargetType.VIDEO, recente,
                ReportReason.CHILD_SAFETY, null);

        List<Report> file = moderation.file(null, 50).items();

        int rangEnfance = indexDe(file, recente);
        int rangSpam = indexDe(file, ancienne);
        assertThat(rangEnfance).isLessThan(rangSpam);
    }

    @Test
    @DisplayName("Des précisions trop longues sont refusées")
    void precisionsTropLongues() {
        assertThatThrownBy(() -> moderation.signaler(signaleur.getId(), TargetType.VIDEO,
                UUID.randomUUID(), ReportReason.SPAM, "x".repeat(501)))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.VALIDATION);
    }

    @Test
    @DisplayName("Un signalement incomplet est refusé")
    void signalementIncomplet() {
        assertThatThrownBy(() -> moderation.signaler(signaleur.getId(), null,
                UUID.randomUUID(), ReportReason.SPAM, null))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.VALIDATION);
    }

    @Test
    @DisplayName("La pagination de la file ne répète pas un signalement")
    void paginationCoherente() {
        for (int i = 0; i < 5; i++) {
            moderation.signaler(TestUsers.active(users).getId(), TargetType.VIDEO,
                    UUID.randomUUID(), ReportReason.SPAM, null);
        }

        ModerationService.Page premiere = moderation.file(null, 2);
        assertThat(premiere.hasMore()).isTrue();

        String[] parties = com.rakire.graphql.Cursors.decode(premiere.nextCursor(), 3);
        ModerationService.Page seconde = moderation.file(new ModerationService.QueueCursor(
                Integer.parseInt(parties[0]), java.time.Instant.parse(parties[1]),
                UUID.fromString(parties[2])), 2);

        assertThat(ids(seconde)).doesNotContainAnyElementsOf(ids(premiere));
    }

    // ------------------------------------------------------------------

    private static List<UUID> ids(ModerationService.Page page) {
        return page.items().stream().map(Report::getId).toList();
    }

    private List<UUID> idsDeLaFile() {
        return ids(moderation.file(null, 50));
    }

    private UUID idDuSignalement(UUID cible) {
        return reports.findAll().stream()
                .filter(r -> r.getTargetId().equals(cible))
                .findFirst().orElseThrow().getId();
    }

    private static int indexDe(List<Report> file, UUID cible) {
        for (int i = 0; i < file.size(); i++) {
            if (file.get(i).getTargetId().equals(cible)) {
                return i;
            }
        }
        return Integer.MAX_VALUE;
    }
}
