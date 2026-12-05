package com.rakire.service;

import com.rakire.domain.enums.DuelStatus;
import com.rakire.domain.enums.NotificationType;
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

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Le vote et la clôture d'un duel. */
@SpringBootTest
@Import({PostgresTestcontainer.class, RakireFixtures.class})
class RakireVoteTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @Autowired
    RakireService rakire;

    @Autowired
    RakireDuelJob job;

    @Autowired
    RakireFixtures fixtures;

    @Autowired
    RakireDuelRepository duels;

    @Autowired
    NotificationService notifications;

    @Autowired
    UserRepository users;

    private User defieur;
    private User adversaire;
    private RakireDuel duel;

    @BeforeEach
    void setUp() {
        defieur = TestUsers.active(users);
        adversaire = TestUsers.active(users);
        RakireAlliance alliance = fixtures.alliance();
        Video defi = fixtures.videoPublique(defieur);
        Video reponse = fixtures.videoPublique(adversaire);

        RakireDuel invitation = rakire.defier(defieur.getId(), adversaire.getId(),
                alliance.getId(), defi.getId());
        duel = rakire.accepter(adversaire.getId(), invitation.getId(), reponse.getId());
    }

    @Test
    @DisplayName("Le vote est compté et la mutation renvoie le compteur à jour")
    void voteCompte() {
        // Un UPDATE en JPQL ne rafraîchit pas les entités déjà chargées : sans précaution,
        // le votant verrait son vote ignoré et voterait de nouveau.
        User spectateur = TestUsers.active(users);

        RakireDuel apres = rakire.voter(spectateur.getId(), duel.getId(), defieur.getId());

        assertThat(apres.getChallengerVotes()).isEqualTo(1);
        assertThat(apres.getOpponentVotes()).isZero();
    }

    @Test
    @DisplayName("Un participant ne vote pas")
    void participantNeVotePas() {
        // Un duel ne se gagne pas en votant pour soi.
        assertThatThrownBy(() -> rakire.voter(defieur.getId(), duel.getId(), defieur.getId()))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.SELF_ACTION);
    }

    @Test
    @DisplayName("On ne vote qu'une fois")
    void unSeulVote() {
        User spectateur = TestUsers.active(users);
        rakire.voter(spectateur.getId(), duel.getId(), defieur.getId());

        assertThatThrownBy(() -> rakire.voter(spectateur.getId(), duel.getId(), adversaire.getId()))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.ALREADY_VOTED);
    }

    @Test
    @DisplayName("Un vote pour quelqu'un qui ne participe pas est refusé")
    void voteHorsDuel() {
        User spectateur = TestUsers.active(users);
        User etranger = TestUsers.active(users);

        assertThatThrownBy(() -> rakire.voter(spectateur.getId(), duel.getId(), etranger.getId()))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.VALIDATION);
    }

    @Test
    @DisplayName("Le vote est fermé une fois le délai passé")
    void voteFerme() {
        duel.setVotingEndsAt(Instant.now().minus(1, ChronoUnit.MINUTES));
        duels.save(duel);
        User spectateur = TestUsers.active(users);

        assertThatThrownBy(() -> rakire.voter(spectateur.getId(), duel.getId(), defieur.getId()))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.DUEL_VOTING_CLOSED);
    }

    @Test
    @DisplayName("Mon vote est retrouvé, et seulement le mien")
    void monVote() {
        User spectateur = TestUsers.active(users);
        User autre = TestUsers.active(users);
        rakire.voter(spectateur.getId(), duel.getId(), adversaire.getId());

        assertThat(rakire.monVote(spectateur.getId(), duel.getId())).isEqualTo(adversaire.getId());
        assertThat(rakire.monVote(autre.getId(), duel.getId())).isNull();
        assertThat(rakire.monVote(null, duel.getId())).isNull();
    }

    @Test
    @DisplayName("La clôture désigne le plus voté et prévient les deux participants")
    void clotureAvecGagnant() {
        rakire.voter(TestUsers.active(users).getId(), duel.getId(), adversaire.getId());
        rakire.voter(TestUsers.active(users).getId(), duel.getId(), adversaire.getId());
        rakire.voter(TestUsers.active(users).getId(), duel.getId(), defieur.getId());

        rakire.cloturer(duel.getId());

        RakireDuel fini = duels.findById(duel.getId()).orElseThrow();
        assertThat(fini.getStatus()).isEqualTo(DuelStatus.FINISHED);
        assertThat(fini.getWinner().getId()).isEqualTo(adversaire.getId());
        assertThat(typesRecus(defieur)).contains(NotificationType.DUEL_RESULT);
        assertThat(typesRecus(adversaire)).contains(NotificationType.DUEL_RESULT);
    }

    @Test
    @DisplayName("Une égalité ne désigne aucun gagnant")
    void clotureSansGagnant() {
        // La rakiré est un jeu de taquineries, pas un classement : l'égalité est un
        // résultat acceptable.
        rakire.voter(TestUsers.active(users).getId(), duel.getId(), defieur.getId());
        rakire.voter(TestUsers.active(users).getId(), duel.getId(), adversaire.getId());

        rakire.cloturer(duel.getId());

        RakireDuel fini = duels.findById(duel.getId()).orElseThrow();
        assertThat(fini.getStatus()).isEqualTo(DuelStatus.FINISHED);
        assertThat(fini.getWinner()).isNull();
    }

    @Test
    @DisplayName("Clôturer deux fois ne relance rien")
    void clotureIdempotente() {
        rakire.cloturer(duel.getId());
        rakire.cloturer(duel.getId());

        assertThat(typesRecus(defieur).stream()
                .filter(t -> t == NotificationType.DUEL_RESULT).count()).isEqualTo(1);
    }

    @Test
    @DisplayName("Le job expire les invitations auxquelles personne n'a répondu")
    void jobExpireLesInvitations() {
        // Sans ce job, une invitation sans réponse resterait « en attente » pour
        // toujours, et l'adversaire n'en serait jamais débarrassé.
        User autre = TestUsers.active(users);
        Video defi = fixtures.videoPublique(defieur);
        RakireDuel invitation = rakire.defier(defieur.getId(), autre.getId(),
                fixtures.alliance().getId(), defi.getId());
        invitation.setExpiresAt(Instant.now().minus(1, ChronoUnit.HOURS));
        duels.save(invitation);

        job.expirerLesInvitations();

        assertThat(duels.findById(invitation.getId()).orElseThrow().getStatus())
                .isEqualTo(DuelStatus.EXPIRED);
    }

    @Test
    @DisplayName("Le job clôture les duels dont le vote est terminé")
    void jobCloture() {
        duel.setVotingEndsAt(Instant.now().minus(1, ChronoUnit.MINUTES));
        duels.save(duel);

        job.cloturerLesVotes();

        assertThat(duels.findById(duel.getId()).orElseThrow().getStatus())
                .isEqualTo(DuelStatus.FINISHED);
    }

    // ------------------------------------------------------------------

    private List<NotificationType> typesRecus(User destinataire) {
        return notifications.page(destinataire.getId(), null, null, 50).items()
                .stream().map(Notification::getType).toList();
    }
}
