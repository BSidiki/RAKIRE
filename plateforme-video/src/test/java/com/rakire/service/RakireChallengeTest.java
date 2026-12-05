package com.rakire.service;

import com.rakire.domain.enums.DuelStatus;
import com.rakire.domain.enums.NotificationType;
import com.rakire.domain.enums.VideoVisibility;
import com.rakire.domain.notification.Notification;
import com.rakire.domain.rakire.RakireAlliance;
import com.rakire.domain.rakire.RakireDuel;
import com.rakire.domain.user.User;
import com.rakire.domain.video.Video;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.RakireAllianceRepository;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Le défi et le consentement.
 *
 * <p>C'est la règle 4.1 qui est vérifiée ici : un duel n'existe que si les deux parties
 * l'acceptent, et le silence ne vaut jamais accord.
 */
@SpringBootTest
@Import({PostgresTestcontainer.class, RakireFixtures.class})
class RakireChallengeTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @Autowired
    RakireService rakire;

    @Autowired
    RakireFixtures fixtures;

    @Autowired
    RakireDuelRepository duels;

    @Autowired
    RakireAllianceRepository alliances;

    @Autowired
    NotificationService notifications;

    @Autowired
    UserRepository users;

    private User defieur;
    private User adversaire;
    private RakireAlliance alliance;

    @BeforeEach
    void setUp() {
        defieur = TestUsers.active(users);
        adversaire = TestUsers.active(users);
        alliance = fixtures.alliance();
    }

    @Test
    @DisplayName("Un défi naît en attente et prévient l'adversaire")
    void defiEnAttente() {
        // « En attente » et non « actif » : tant que l'adversaire n'a pas accepté, il n'y
        // a pas de duel, seulement une proposition.
        RakireDuel duel = defier();

        assertThat(duel.getStatus()).isEqualTo(DuelStatus.PENDING);
        assertThat(typesRecus(adversaire)).contains(NotificationType.DUEL_INVITE);
    }

    @Test
    @DisplayName("On ne se défie pas soi-même")
    void pasDeDefiDeSoi() {
        Video mienne = fixtures.videoPublique(defieur);

        assertThatThrownBy(() -> rakire.defier(defieur.getId(), defieur.getId(),
                alliance.getId(), mienne.getId()))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.SELF_ACTION);
    }

    @Test
    @DisplayName("Un second défi en attente vers la même personne est refusé")
    void pasDeDefiEnBoucle() {
        // Sans cette limite, l'exigence de consentement se retournerait en moyen de
        // harcèlement : il suffirait de redéfier sans fin.
        defier();
        Video autre = fixtures.videoPublique(defieur);

        assertThatThrownBy(() -> rakire.defier(defieur.getId(), adversaire.getId(),
                alliance.getId(), autre.getId()))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.DUEL_ALREADY_PENDING);
    }

    @Test
    @DisplayName("Une alliance non reconnue est refusée")
    void allianceInconnue() {
        // Le duel référence une alliance reconnue, jamais l'appartenance de quiconque :
        // c'est ce catalogue qui encadre la taquinerie.
        RakireAlliance retiree = fixtures.alliance();
        retiree.setActive(false);
        alliances.save(retiree);
        Video mienne = fixtures.videoPublique(defieur);

        assertThatThrownBy(() -> rakire.defier(defieur.getId(), adversaire.getId(),
                retiree.getId(), mienne.getId()))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    @DisplayName("Engager une vidéo qui n'est pas publique est refusé")
    void videoPriveeRefusee() {
        // Un duel est regardé et voté : y engager une vidéo privée la rendrait visible
        // par ce détour.
        Video privee = fixtures.video(defieur, VideoVisibility.PRIVATE);

        assertThatThrownBy(() -> rakire.defier(defieur.getId(), adversaire.getId(),
                alliance.getId(), privee.getId()))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    @DisplayName("Engager la vidéo de quelqu'un d'autre est refusé")
    void videoDautruiRefusee() {
        Video sienne = fixtures.videoPublique(adversaire);

        assertThatThrownBy(() -> rakire.defier(defieur.getId(), adversaire.getId(),
                alliance.getId(), sienne.getId()))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    @DisplayName("Accepter active le duel et prévient le défieur")
    void accepter() {
        RakireDuel duel = defier();
        Video reponse = fixtures.videoPublique(adversaire);

        RakireDuel actif = rakire.accepter(adversaire.getId(), duel.getId(), reponse.getId());

        assertThat(actif.getStatus()).isEqualTo(DuelStatus.ACTIVE);
        assertThat(actif.getVotingEndsAt()).isNotNull();
        assertThat(typesRecus(defieur)).contains(NotificationType.DUEL_ACCEPTED);
    }

    @Test
    @DisplayName("Un tiers ne peut pas accepter à la place de l'adversaire")
    void seulLadversaireAccepte() {
        // Le consentement est personnel : personne ne le donne à la place d'un autre.
        RakireDuel duel = defier();
        User tiers = TestUsers.active(users);
        Video sienne = fixtures.videoPublique(tiers);

        assertThatThrownBy(() -> rakire.accepter(tiers.getId(), duel.getId(), sienne.getId()))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    @DisplayName("Une invitation expirée ne peut plus être acceptée")
    void invitationExpiree() {
        // Le silence ne vaut pas accord : passé le délai, l'invitation est éteinte.
        RakireDuel duel = defier();
        duel.setExpiresAt(Instant.now().minus(1, ChronoUnit.HOURS));
        duels.save(duel);
        Video reponse = fixtures.videoPublique(adversaire);

        assertThatThrownBy(() -> rakire.accepter(adversaire.getId(), duel.getId(), reponse.getId()))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.DUEL_INVITATION_CLOSED);
    }

    @Test
    @DisplayName("Refuser ferme définitivement l'invitation")
    void refuser() {
        RakireDuel duel = defier();

        assertThat(rakire.refuser(adversaire.getId(), duel.getId()).getStatus())
                .isEqualTo(DuelStatus.DECLINED);
    }

    @Test
    @DisplayName("Un duel refusé ne peut plus être accepté")
    void refusDefinitif() {
        // On ne revient pas sur un refus : sinon la pression sociale ferait le reste.
        RakireDuel duel = defier();
        rakire.refuser(adversaire.getId(), duel.getId());
        Video reponse = fixtures.videoPublique(adversaire);

        assertThatThrownBy(() -> rakire.accepter(adversaire.getId(), duel.getId(), reponse.getId()))
                .isInstanceOf(ApiException.class);
    }

    // ------------------------------------------------------------------

    private RakireDuel defier() {
        Video defi = fixtures.videoPublique(defieur);
        return rakire.defier(defieur.getId(), adversaire.getId(), alliance.getId(), defi.getId());
    }

    private java.util.List<NotificationType> typesRecus(User destinataire) {
        return notifications.page(destinataire.getId(), null, null, 50).items()
                .stream().map(Notification::getType).toList();
    }
}
