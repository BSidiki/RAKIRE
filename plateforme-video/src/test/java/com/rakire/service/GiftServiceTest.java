package com.rakire.service;

import com.rakire.domain.enums.LedgerKind;
import com.rakire.domain.enums.NotificationType;
import com.rakire.domain.enums.UserStatus;
import com.rakire.domain.monetization.Gift;
import com.rakire.domain.monetization.GiftSend;
import com.rakire.domain.user.User;
import com.rakire.domain.video.Video;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.GiftRepository;
import com.rakire.repository.LedgerEntryRepository;
import com.rakire.repository.NotificationRepository;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Offrir un cadeau : l'argent bouge, donc tout est vérifié en base avant (R45).
 */
@SpringBootTest
@Import({PostgresTestcontainer.class, RakireFixtures.class})
class GiftServiceTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @Autowired
    GiftService cadeaux;

    @Autowired
    LiveService lives;

    @Autowired
    GiftRepository gifts;

    @Autowired
    UserRepository users;

    @Autowired
    LedgerEntryRepository ledger;

    @Autowired
    NotificationRepository notifications;

    @Autowired
    RakireFixtures fixtures;

    @Autowired
    JdbcTemplate jdbc;

    private User fan;
    private User createur;
    private Gift balafon;

    @BeforeEach
    void setUp() {
        fan = TestUsers.active(users);
        createur = TestUsers.active(users);
        portefeuille(fan, 1000);
        portefeuille(createur, 0);
        // Le catalogue de départ (V11) : Balafon, 250 pièces, 150 F pour le créateur.
        balafon = gifts.findByActiveTrueOrderByCoinCostAsc().stream()
                .filter(g -> g.getIconKey().endsWith("balafon")).findFirst().orElseThrow();
    }

    @Test
    @DisplayName("Offrir débite les pièces, crédite 60 % au créateur, écrit le grand livre et le notifie")
    void offrir() {
        Video video = fixtures.videoPublique(createur);

        GiftSend envoi = cadeaux.sendGift(fan.getId(), createur.getId(), balafon.getId(), 2,
                video.getId(), null, null);

        assertThat(envoi.getCoinsSpent()).isEqualTo(500);
        assertThat(pieces(fan)).isEqualTo(500);
        assertThat(gains(createur)).isEqualTo(300);
        assertThat(ledger.pageFirst(createur.getId(), org.springframework.data.domain.PageRequest.of(0, 5)))
                .anySatisfy(e -> assertThat(e.getKind()).isEqualTo(LedgerKind.GIFT_RECEIVED));
        assertThat(notifications.findAll()).anySatisfy(n -> {
            assertThat(n.getRecipientId()).isEqualTo(createur.getId());
            assertThat(n.getType()).isEqualTo(NotificationType.GIFT);
            assertThat(n.getTargetId()).isEqualTo(video.getId());
        });
    }

    @Test
    @DisplayName("Solde insuffisant : rien ne bouge")
    void soldeInsuffisant() {
        assertCode(() -> cadeaux.sendGift(fan.getId(), createur.getId(), balafon.getId(), 5,
                null, null, null), ErrorCode.INSUFFICIENT_COINS);
        assertThat(pieces(fan)).isEqualTo(1000);
    }

    @Test
    @DisplayName("Un mineur n'offre pas de cadeau")
    void mineur() {
        fan.setBirthDate(LocalDate.now().minusYears(16));
        users.save(fan);
        assertCode(() -> cadeaux.sendGift(fan.getId(), createur.getId(), balafon.getId(), 1,
                null, null, null), ErrorCode.AGE_RESTRICTED);
    }

    @Test
    @DisplayName("Un compte suspendu n'offre plus, même avec un jeton encore valide")
    void compteSuspendu() {
        fan.setStatus(UserStatus.SUSPENDED);
        users.save(fan);
        assertCode(() -> cadeaux.sendGift(fan.getId(), createur.getId(), balafon.getId(), 1,
                null, null, null), ErrorCode.ACCOUNT_DISABLED);
    }

    @Test
    @DisplayName("Un blocage, dans un sens ou dans l'autre, interdit le cadeau")
    void blocage() {
        jdbc.update("insert into user_blocks (blocker_id, blocked_id) values (?, ?)",
                createur.getId(), fan.getId());
        assertCode(() -> cadeaux.sendGift(fan.getId(), createur.getId(), balafon.getId(), 1,
                null, null, null), ErrorCode.USER_BLOCKED);
        assertThat(pieces(fan)).isEqualTo(1000);
    }

    @Test
    @DisplayName("Le contexte doit désigner le destinataire : pas la vidéo ni le direct d'un autre")
    void contexte() {
        User autre = TestUsers.active(users);
        autre.setLiveEnabled(true);
        users.save(autre);
        Video videoDUnAutre = fixtures.videoPublique(autre);
        UUID directDUnAutre = lives.ouvrir(autre.getId(), "Direct", null, null).live().getId();

        assertCode(() -> cadeaux.sendGift(fan.getId(), createur.getId(), balafon.getId(), 1,
                videoDUnAutre.getId(), null, null), ErrorCode.NOT_FOUND);
        assertCode(() -> cadeaux.sendGift(fan.getId(), createur.getId(), balafon.getId(), 1,
                null, directDUnAutre, null), ErrorCode.NOT_FOUND);
        assertThat(pieces(fan)).isEqualTo(1000);
    }

    @Test
    @DisplayName("Quantité hors bornes, ou cadeau à soi-même : refusés")
    void bornes() {
        assertCode(() -> cadeaux.sendGift(fan.getId(), createur.getId(), balafon.getId(), 101,
                null, null, null), ErrorCode.VALIDATION);
        assertCode(() -> cadeaux.sendGift(fan.getId(), fan.getId(), balafon.getId(), 1,
                null, null, null), ErrorCode.SELF_ACTION);
    }

    // ------------------------------------------------------------------

    private void portefeuille(User user, long pieces) {
        jdbc.update("insert into wallets (user_id, coin_balance, earnings_xof) values (?, ?, 0)",
                user.getId(), pieces);
    }

    private long pieces(User user) {
        return jdbc.queryForObject("select coin_balance from wallets where user_id = ?", Long.class, user.getId());
    }

    private long gains(User user) {
        return jdbc.queryForObject("select earnings_xof from wallets where user_id = ?", Long.class, user.getId());
    }

    private static void assertCode(org.assertj.core.api.ThrowableAssert.ThrowingCallable appel, ErrorCode code) {
        assertThatThrownBy(appel)
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(code);
    }
}
