package com.rakire.service;

import com.rakire.domain.enums.LiveStatus;
import com.rakire.domain.live.LiveStream;
import com.rakire.domain.user.User;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.LiveStreamRepository;
import com.rakire.repository.UserRepository;
import com.rakire.security.Hashing;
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

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Ouverture d'un direct, chat et sanctions. */
@SpringBootTest
@Import(PostgresTestcontainer.class)
class LiveServiceTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @Autowired
    LiveService lives;

    @Autowired
    LiveStreamRepository depot;

    @Autowired
    LiveIngestService ingestion;

    @Autowired
    UserRepository users;

    private User hote;

    @BeforeEach
    void setUp() {
        hote = TestUsers.active(users);
        hote.setLiveEnabled(true);
        users.save(hote);
    }

    @Test
    @DisplayName("Ouvrir un direct rend la clé de diffusion une seule fois")
    void ouvrir() {
        LiveService.Ouverture ouverture = lives.ouvrir(hote.getId(), "Mon direct", null, null);

        assertThat(ouverture.streamKey()).isNotBlank();
        assertThat(ouverture.live().getStatus()).isEqualTo(LiveStatus.LIVE);
        assertThat(ouverture.live().getStartedAt()).isNotNull();
    }

    @Test
    @DisplayName("Seul le condensat de la clé est conservé")
    void cleJamaisEnClair() {
        // Qui perd sa clé en redemande une : personne, pas même nous, ne peut la retrouver.
        LiveService.Ouverture ouverture = lives.ouvrir(hote.getId(), "Direct", null, null);

        LiveStream relu = depot.findById(ouverture.live().getId()).orElseThrow();
        assertThat(relu.getStreamKeyHash())
                .isNotEqualTo(ouverture.streamKey())
                .isEqualTo(Hashing.sha256Hex(ouverture.streamKey()));
    }

    @Test
    @DisplayName("Un compte non autorisé ne peut pas diffuser")
    void liveEnabledExige() {
        User ordinaire = TestUsers.active(users);

        assertThatThrownBy(() -> lives.ouvrir(ordinaire.getId(), "Essai", null, null))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
    }

    @Test
    @DisplayName("Un mineur ne peut pas diffuser en direct")
    void ageMinimumExige() {
        // Un direct ne se rattrape pas : ce qui y est dit est vu avant toute modération.
        User jeune = TestUsers.active(users);
        jeune.setLiveEnabled(true);
        jeune.setBirthDate(LocalDate.now().minusYears(15));
        users.save(jeune);

        assertThatThrownBy(() -> lives.ouvrir(jeune.getId(), "Essai", null, null))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
    }

    @Test
    @DisplayName("Un direct programmé n'est pas encore en cours")
    void directProgramme() {
        LiveService.Ouverture ouverture = lives.ouvrir(hote.getId(), "Plus tard",
                java.time.Instant.now().plusSeconds(3600), null);

        assertThat(ouverture.live().getStatus()).isEqualTo(LiveStatus.SCHEDULED);
        assertThat(ouverture.live().getStartedAt()).isNull();
    }

    @Test
    @DisplayName("Terminer est réservé à l'hôte, et idempotent")
    void terminer() {
        LiveStream live = lives.ouvrir(hote.getId(), "Direct", null, null).live();
        User tiers = TestUsers.active(users);

        assertThatThrownBy(() -> lives.terminer(tiers.getId(), live.getId()))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.NOT_FOUND);

        assertThat(lives.terminer(hote.getId(), live.getId()).getStatus()).isEqualTo(LiveStatus.ENDED);
        assertThat(lives.terminer(hote.getId(), live.getId()).getStatus()).isEqualTo(LiveStatus.ENDED);
    }

    @Test
    @DisplayName("Le chat n'accepte que les directs en cours")
    void chatSeulementEnDirect() {
        LiveStream live = lives.ouvrir(hote.getId(), "Direct", null, null).live();
        User spectateur = TestUsers.active(users);
        lives.terminer(hote.getId(), live.getId());

        assertThatThrownBy(() -> lives.ecrireAuChat(spectateur.getId(), live.getId(), "Salut"))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    @DisplayName("Un message de chat vide est refusé")
    void chatVide() {
        LiveStream live = lives.ouvrir(hote.getId(), "Direct", null, null).live();
        User spectateur = TestUsers.active(users);

        assertThatThrownBy(() -> lives.ecrireAuChat(spectateur.getId(), live.getId(), "  "))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.VALIDATION);
    }

    @Test
    @DisplayName("Une personne bannie ne peut plus écrire")
    void banniNePeutPlusEcrire() {
        LiveStream live = lives.ouvrir(hote.getId(), "Direct", null, null).live();
        User genant = TestUsers.active(users);
        lives.ecrireAuChat(genant.getId(), live.getId(), "Avant le bannissement");

        lives.bannir(hote.getId(), live.getId(), genant.getId());

        assertThatThrownBy(() -> lives.ecrireAuChat(genant.getId(), live.getId(), "Après"))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
    }

    @Test
    @DisplayName("Seul l'hôte bannit, et pas lui-même")
    void bannissementReserve() {
        LiveStream live = lives.ouvrir(hote.getId(), "Direct", null, null).live();
        User spectateur = TestUsers.active(users);

        assertThatThrownBy(() -> lives.bannir(spectateur.getId(), live.getId(), hote.getId()))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.NOT_FOUND);

        assertThatThrownBy(() -> lives.bannir(hote.getId(), live.getId(), hote.getId()))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.SELF_ACTION);
    }

    @Test
    @DisplayName("Bannir deux fois ne change rien")
    void bannissementIdempotent() {
        LiveStream live = lives.ouvrir(hote.getId(), "Direct", null, null).live();
        User genant = TestUsers.active(users);

        assertThat(lives.bannir(hote.getId(), live.getId(), genant.getId())).isTrue();
        assertThat(lives.bannir(hote.getId(), live.getId(), genant.getId())).isTrue();
    }

    @Test
    @DisplayName("Seuls les directs en cours dont l'image arrive sont listés")
    void listeDesDirects() {
        LiveStream enCours = lives.ouvrir(hote.getId(), "En cours", null, null).live();
        LiveStream sansImage = lives.ouvrir(hote.getId(), "Sans image", null, null).live();
        LiveStream termine = lives.ouvrir(hote.getId(), "Terminé", null, null).live();
        ingestion.signalRecu("live/" + enCours.getId());
        ingestion.signalRecu("live/" + termine.getId());
        lives.terminer(hote.getId(), termine.getId());

        var ids = lives.enCours(null, null, 50).items().stream().map(LiveStream::getId).toList();

        assertThat(ids).contains(enCours.getId())
                .doesNotContain(termine.getId())
                .as("ouvert, mais rien à regarder").doesNotContain(sansImage.getId());
    }
}
