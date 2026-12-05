package com.rakire.service;

import com.rakire.domain.enums.DuelStatus;
import com.rakire.domain.enums.NotificationType;
import com.rakire.domain.enums.RakireGroupType;
import com.rakire.domain.notification.Notification;
import com.rakire.domain.rakire.RakireAlliance;
import com.rakire.domain.rakire.RakireDuel;
import com.rakire.domain.user.User;
import com.rakire.domain.video.Video;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.RakireDuelRepository;
import com.rakire.repository.UserRepository;
import com.rakire.support.PostgresTestcontainer;
import com.rakire.support.RakireFixtures;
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

/**
 * Ce que la suspension d'une alliance fait aux duels qu'elle encadrait.
 *
 * <p>Les duels en attente sont annulés — leur cadre a disparu et personne n'a encore
 * consenti. Les duels en cours sont masqués : les annuler effacerait un échange déjà
 * public, alors que les masquer le retire sans le nier.
 */
@SpringBootTest
@Import({PostgresTestcontainer.class, RakireFixtures.class})
class RakireSuspensionTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @Autowired
    RakireGovernanceService gouvernance;

    @Autowired
    RakireService rakire;

    @Autowired
    RakireDuelJob job;

    @Autowired
    NotificationService notifications;

    @Autowired
    RakireDuelRepository duels;

    @Autowired
    RakireFixtures fixtures;

    @Autowired
    UserRepository users;

    private User defieur;
    private User adversaire;
    private RakireAlliance alliance;

    @BeforeEach
    void setUp() {
        defieur = TestUsers.active(users);
        adversaire = TestUsers.active(users);
        alliance = gouvernance.creerUneAlliance(TestUsers.moderator(users).getId(),
                "Groupe " + UUID.randomUUID(), RakireGroupType.ETHNIE,
                "Groupe " + UUID.randomUUID(), RakireGroupType.ETHNIE,
                "BF", null, "Oralité recueillie", null);
        gouvernance.activer(TestUsers.moderator(users).getId(), alliance.getId(), null);
    }

    @Test
    @DisplayName("Un duel en attente est annulé")
    void duelEnAttenteAnnule() {
        // Son cadre a disparu, et personne n'a encore consenti.
        RakireDuel invitation = defier();

        suspendre();

        assertThat(relu(invitation).getStatus()).isEqualTo(DuelStatus.CANCELLED);
    }

    @Test
    @DisplayName("Un duel en cours est masqué, pas annulé")
    void duelEnCoursMasque() {
        // L'annuler effacerait un échange déjà public ; le masquer le retire sans le nier.
        RakireDuel actif = accepter(defier());

        suspendre();

        RakireDuel relu = relu(actif);
        assertThat(relu.getStatus()).isEqualTo(DuelStatus.ACTIVE);
        assertThat(relu.getHiddenAt()).isNotNull();
    }

    @Test
    @DisplayName("Un duel masqué disparaît des listes et n'est plus lisible")
    void duelMasqueInvisible() {
        RakireDuel actif = accepter(defier());

        suspendre();

        assertThat(rakire.duelsEnCours(null, 50).items())
                .noneSatisfy(d -> assertThat(d.getId()).isEqualTo(actif.getId()));
        assertThat(rakire.parId(actif.getId())).isNull();
    }

    @Test
    @DisplayName("Le vote se ferme sur un duel masqué")
    void voteFermeSurDuelMasque() {
        // Laisser voter sur ce que plus personne ne voit donnerait un résultat bâti sur
        // les seuls votes antérieurs à la suspension.
        RakireDuel actif = accepter(defier());
        suspendre();
        User spectateur = TestUsers.active(users);

        assertThatThrownBy(() -> rakire.voter(spectateur.getId(), actif.getId(), defieur.getId()))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.DUEL_VOTING_CLOSED);
    }

    @Test
    @DisplayName("Un duel masqué n'est jamais clôturé, donc sans gagnant")
    void pasDeGagnantSurUnDuelMasque() {
        RakireDuel actif = accepter(defier());
        suspendre();
        RakireDuel masque = relu(actif);
        masque.setVotingEndsAt(java.time.Instant.now().minusSeconds(60));
        duels.save(masque);

        job.cloturerLesVotes();

        assertThat(relu(actif).getWinner()).isNull();
        assertThat(relu(actif).getStatus()).isEqualTo(DuelStatus.ACTIVE);
    }

    @Test
    @DisplayName("Les deux participants reçoivent un message neutre")
    void notificationNeutre() {
        // Ni motif, ni nom de groupe : la décision porte sur un catalogue, la faire porter
        // à des personnes serait injuste.
        accepter(defier());

        suspendre();

        assertThat(typesRecus(defieur)).contains(NotificationType.DUEL_WITHDRAWN);
        assertThat(typesRecus(adversaire)).contains(NotificationType.DUEL_WITHDRAWN);
        assertThat(notifications.page(defieur.getId(), null, null, 50).items())
                .filteredOn(n -> n.getType() == NotificationType.DUEL_WITHDRAWN)
                .allSatisfy(n -> assertThat(n.getActorId())
                        .as("aucun acteur désigné : personne n'est mis en cause")
                        .isNull());
    }

    @Test
    @DisplayName("Un duel déjà terminé n'est pas touché")
    void duelTermineIntact() {
        RakireDuel actif = accepter(defier());
        rakire.cloturer(actif.getId());

        suspendre();

        assertThat(relu(actif).getStatus()).isEqualTo(DuelStatus.FINISHED);
        assertThat(relu(actif).getHiddenAt()).isNull();
    }

    @Test
    @DisplayName("On ne peut plus défier sous une alliance suspendue")
    void plusDeDefiApresSuspension() {
        suspendre();
        Video defi = fixtures.videoPublique(defieur);

        assertThatThrownBy(() -> rakire.defier(defieur.getId(), adversaire.getId(),
                alliance.getId(), defi.getId()))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    // ------------------------------------------------------------------

    private void suspendre() {
        gouvernance.suspendre(TestUsers.moderator(users).getId(), alliance.getId(),
                "Contestée par les dépositaires");
    }

    private RakireDuel defier() {
        Video defi = fixtures.videoPublique(defieur);
        return rakire.defier(defieur.getId(), adversaire.getId(), alliance.getId(), defi.getId());
    }

    private RakireDuel accepter(RakireDuel invitation) {
        Video reponse = fixtures.videoPublique(adversaire);
        return rakire.accepter(adversaire.getId(), invitation.getId(), reponse.getId());
    }

    private RakireDuel relu(RakireDuel duel) {
        return duels.findById(duel.getId()).orElseThrow();
    }

    private List<NotificationType> typesRecus(User destinataire) {
        return notifications.page(destinataire.getId(), null, null, 50).items()
                .stream().map(Notification::getType).toList();
    }
}
