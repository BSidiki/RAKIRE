package com.rakire.service;

import com.rakire.domain.enums.AllianceEventAction;
import com.rakire.domain.enums.RakireGroupType;
import com.rakire.domain.enums.SuggestionStatus;
import com.rakire.domain.rakire.AllianceSuggestion;
import com.rakire.domain.rakire.RakireAlliance;
import com.rakire.domain.user.User;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.RakireAllianceRepository;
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

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * La gouvernance du catalogue.
 *
 * <p>Ce qui se vérifie ici : rien n'est publié automatiquement, et chaque décision laisse
 * une trace. Le catalogue est une donnée culturelle, il ne doit jamais pouvoir s'enrichir
 * tout seul.
 */
@SpringBootTest
@Import(PostgresTestcontainer.class)
class RakireGovernanceTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @Autowired
    RakireGovernanceService gouvernance;

    @Autowired
    RakireAllianceRepository alliances;

    @Autowired
    UserRepository users;

    private User moderateur;

    @BeforeEach
    void setUp() {
        moderateur = TestUsers.moderator(users);
    }

    @Test
    @DisplayName("Une alliance naît inactive, même créée par un modérateur")
    void naitInactive() {
        // Créer et valider d'un même geste rendrait la relecture impossible.
        RakireAlliance alliance = creer();

        assertThat(alliance.isActive()).isFalse();
        assertThat(alliance.getValidatedAt()).isNull();
    }

    @Test
    @DisplayName("Une alliance inactive n'apparaît pas dans le catalogue public")
    void inactiveInvisible() {
        RakireAlliance alliance = creer();

        assertThat(alliances.findActiveWithGroups())
                .noneSatisfy(a -> assertThat(a.getId()).isEqualTo(alliance.getId()));
    }

    @Test
    @DisplayName("Activer exige des sources")
    void activationExigeDesSources() {
        // Une alliance sans provenance n'est qu'une affirmation ; l'activer la donnerait
        // pour établie.
        RakireAlliance alliance = creer();
        alliance.setSources(null);
        alliances.save(alliance);

        assertThatThrownBy(() -> gouvernance.activer(moderateur.getId(), alliance.getId(), null))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.VALIDATION);
    }

    @Test
    @DisplayName("Activer consigne le validateur et la date")
    void activationTracee() {
        RakireAlliance alliance = creer();

        RakireAlliance active = gouvernance.activer(moderateur.getId(), alliance.getId(),
                "Validée en comité");

        assertThat(active.isActive()).isTrue();
        assertThat(active.getValidatedBy()).isEqualTo(moderateur.getId());
        assertThat(active.getValidatedAt()).isNotNull();
        assertThat(gouvernance.journalDe(alliance.getId()))
                .extracting(e -> e.getAction())
                .contains(AllianceEventAction.CREATED, AllianceEventAction.ACTIVATED);
    }

    @Test
    @DisplayName("Suspendre exige un motif")
    void suspensionExigeUnMotif() {
        // Une décision culturelle sans motif ne se relit pas.
        RakireAlliance alliance = creer();

        assertThatThrownBy(() -> gouvernance.suspendre(moderateur.getId(), alliance.getId(), "  "))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.VALIDATION);
    }

    @Test
    @DisplayName("Le motif de suspension est conservé et journalisé")
    void suspensionTracee() {
        RakireAlliance alliance = creer();
        gouvernance.activer(moderateur.getId(), alliance.getId(), null);

        RakireAlliance suspendue = gouvernance.suspendre(moderateur.getId(), alliance.getId(),
                "Contestée par les dépositaires");

        assertThat(suspendue.isActive()).isFalse();
        assertThat(suspendue.getSuspendedReason()).isEqualTo("Contestée par les dépositaires");
        assertThat(gouvernance.journalDe(alliance.getId()))
                .anySatisfy(e -> {
                    assertThat(e.getAction()).isEqualTo(AllianceEventAction.SUSPENDED);
                    assertThat(e.getReason()).isEqualTo("Contestée par les dépositaires");
                    assertThat(e.getActorId()).isEqualTo(moderateur.getId());
                });
    }

    @Test
    @DisplayName("Réactiver efface le motif de suspension mais pas le journal")
    void reactivation() {
        // Le journal doit laisser voir la suspension ET la réactivation.
        RakireAlliance alliance = creer();
        gouvernance.activer(moderateur.getId(), alliance.getId(), null);
        gouvernance.suspendre(moderateur.getId(), alliance.getId(), "Doute");

        RakireAlliance reactivee = gouvernance.activer(moderateur.getId(), alliance.getId(),
                "Doute levé");

        assertThat(reactivee.isActive()).isTrue();
        assertThat(reactivee.getSuspendedReason()).isNull();
        assertThat(gouvernance.journalDe(alliance.getId())).hasSize(4);
    }

    @Test
    @DisplayName("Une proposition n'est jamais publiée automatiquement")
    void propositionNePublieRien() {
        // C'est le garde-fou central : le catalogue ne doit pas pouvoir s'enrichir seul.
        User habitant = TestUsers.active(users);
        long avant = alliances.count();

        gouvernance.proposer(habitant.getId(), "Groupe " + UUID.randomUUID(),
                "Groupe " + UUID.randomUUID(), "Se taquinent aux mariages", "Oralité locale");

        assertThat(alliances.count()).isEqualTo(avant);
    }

    @Test
    @DisplayName("Retenir une proposition ne crée toujours aucune alliance")
    void retenirNeCreeRien() {
        User habitant = TestUsers.active(users);
        AllianceSuggestion proposition = gouvernance.proposer(habitant.getId(),
                "Groupe " + UUID.randomUUID(), "Groupe " + UUID.randomUUID(), null, "Oralité");
        long avant = alliances.count();

        AllianceSuggestion retenue = gouvernance.statuer(moderateur.getId(), proposition.getId(),
                true, "À créer après vérification");

        assertThat(retenue.getStatus()).isEqualTo(SuggestionStatus.ACCEPTED);
        assertThat(alliances.count())
                .as("retenir signale l'intérêt, un modérateur crée ensuite à la main")
                .isEqualTo(avant);
    }

    @Test
    @DisplayName("Une seule proposition en attente à la fois")
    void unePropositionALaFois() {
        User habitant = TestUsers.active(users);
        gouvernance.proposer(habitant.getId(), "Groupe " + UUID.randomUUID(),
                "Groupe " + UUID.randomUUID(), null, null);

        assertThatThrownBy(() -> gouvernance.proposer(habitant.getId(),
                "Groupe " + UUID.randomUUID(), "Groupe " + UUID.randomUUID(), null, null))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.VALIDATION);
    }

    @Test
    @DisplayName("Une proposition déjà examinée ne se réexamine pas")
    void propositionExamineeUneFois() {
        User habitant = TestUsers.active(users);
        AllianceSuggestion proposition = gouvernance.proposer(habitant.getId(),
                "Groupe " + UUID.randomUUID(), "Groupe " + UUID.randomUUID(), null, null);
        gouvernance.statuer(moderateur.getId(), proposition.getId(), false, "Hors sujet");

        assertThatThrownBy(() -> gouvernance.statuer(moderateur.getId(), proposition.getId(),
                true, null))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.VALIDATION);
    }

    @Test
    @DisplayName("Une alliance ne lie pas un groupe à lui-même")
    void pasDAllianceAvecSoi() {
        String nom = "Groupe " + UUID.randomUUID();

        assertThatThrownBy(() -> gouvernance.creerUneAlliance(moderateur.getId(),
                nom, RakireGroupType.ETHNIE, nom, RakireGroupType.ETHNIE,
                "BF", null, "Oralité", null))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.VALIDATION);
    }

    @Test
    @DisplayName("Le type d'un groupe est conservé : la rakiré ne lie pas que des ethnies")
    void typeDeGroupeConserve() {
        RakireAlliance alliance = gouvernance.creerUneAlliance(moderateur.getId(),
                "Patronyme " + UUID.randomUUID(), RakireGroupType.PATRONYME,
                "Localité " + UUID.randomUUID(), RakireGroupType.LOCALITE,
                "BF", null, "Oralité recueillie", "Pas de sujets religieux");

        assertThat(alliance.getGroupA().getType()).isIn(RakireGroupType.PATRONYME,
                RakireGroupType.LOCALITE);
        assertThat(alliance.getForbiddenTopics()).isEqualTo("Pas de sujets religieux");
    }

    // ------------------------------------------------------------------

    private RakireAlliance creer() {
        return gouvernance.creerUneAlliance(moderateur.getId(),
                "Groupe " + UUID.randomUUID(), RakireGroupType.ETHNIE,
                "Groupe " + UUID.randomUUID(), RakireGroupType.ETHNIE,
                "BF", "Alliance d'essai", "Oralité recueillie sur place", null);
    }
}
