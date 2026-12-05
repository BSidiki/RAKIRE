package com.rakire.service;

import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.SignedJWT;
import com.rakire.domain.enums.NotificationType;
import com.rakire.domain.enums.RakireRoomStatus;
import com.rakire.domain.rakire.RakireAlliance;
import com.rakire.domain.rakire.RakireRoom;
import com.rakire.domain.user.User;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.NotificationRepository;
import com.rakire.repository.RakireRoomRepository;
import com.rakire.repository.UserRepository;
import com.rakire.support.PostgresTestcontainer;
import com.rakire.support.RakireFixtures;
import com.rakire.support.TestSecrets;
import com.rakire.support.TestUsers;
import org.assertj.core.api.ThrowableAssert;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Salons rakiré : consentement, modérateur obligatoire, jetons aux droits du rôle, et
 * retrait immédiat quand l'alliance est suspendue.
 */
@SpringBootTest
@Import({PostgresTestcontainer.class, RakireFixtures.class})
class RakireRoomServiceTest {

    private static final String SECRET = "secret-livekit-de-test-au-moins-32-caracteres";

    @DynamicPropertySource
    static void proprietes(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
        registry.add("app.rakire-room.livekit-api-key", () -> "cle-de-test");
        registry.add("app.rakire-room.livekit-api-secret", () -> SECRET);
    }

    @Autowired
    RakireRoomService salons;

    @Autowired
    RakireGovernanceService gouvernance;

    @Autowired
    RakireRoomSteps etapes;

    @Autowired
    RakireRoomRepository depot;

    @Autowired
    UserRepository users;

    @Autowired
    NotificationRepository notifications;

    @Autowired
    RakireFixtures fixtures;

    @Autowired
    JdbcTemplate jdbc;

    private User awa;
    private User kouka;
    private User moderateur;
    private RakireAlliance alliance;

    @BeforeEach
    void setUp() {
        awa = hote();
        kouka = hote();
        moderateur = TestUsers.moderator(users);
        alliance = fixtures.alliance();
    }

    private User hote() {
        User u = TestUsers.active(users);
        u.setLiveEnabled(true);
        return users.save(u);
    }

    private RakireRoom proposer() {
        return salons.proposer(awa.getId(), kouka.getId(), alliance.getId(), "Salon d'essai", null);
    }

    private RakireRoom pret() {
        RakireRoom s = proposer();
        salons.accepter(kouka.getId(), s.getId());
        salons.prendreEnCharge(moderateur.getId(), s.getId());
        return s;
    }

    private RakireRoomStatus statut(RakireRoom s) {
        return depot.findById(s.getId()).orElseThrow().getStatus();
    }

    // ------------------------------------------------------------------ consentement

    @Test
    @DisplayName("Un salon naît en attente, et l'invité est prévenu")
    void proposition() {
        RakireRoom s = proposer();
        assertThat(s.getStatus()).isEqualTo(RakireRoomStatus.PROPOSED);
        assertThat(notifications.findAll()).anySatisfy(n -> {
            assertThat(n.getRecipientId()).isEqualTo(kouka.getId());
            assertThat(n.getType()).isEqualTo(NotificationType.ROOM_INVITE);
        });
    }

    @Test
    @DisplayName("Refusé : soi-même, invité non autorisé à animer, blocage, alliance inactive")
    void refusDeProposition() {
        assertCode(() -> salons.proposer(awa.getId(), awa.getId(), alliance.getId(), null, null),
                ErrorCode.SELF_ACTION);

        User spectateur = TestUsers.active(users);
        assertCode(() -> salons.proposer(awa.getId(), spectateur.getId(), alliance.getId(), null, null),
                ErrorCode.FORBIDDEN);

        User bloqueur = hote();
        jdbc.update("insert into user_blocks (blocker_id, blocked_id) values (?, ?)",
                bloqueur.getId(), awa.getId());
        assertCode(() -> salons.proposer(awa.getId(), bloqueur.getId(), alliance.getId(), null, null),
                ErrorCode.USER_BLOCKED);

        alliance.setActive(false);
        jdbc.update("update rakire_alliances set active = false where id = ?", alliance.getId());
        assertCode(() -> salons.proposer(awa.getId(), kouka.getId(), alliance.getId(), null, null),
                ErrorCode.NOT_FOUND);
    }

    @Test
    @DisplayName("Une seule invitation en attente à la fois vers la même personne")
    void uneSeuleEnAttente() {
        proposer();
        assertCode(this::proposer, ErrorCode.ROOM_ALREADY_PENDING);
    }

    @Test
    @DisplayName("Seul l'invité accepte ; une invitation expirée ne s'accepte plus")
    void consentement() {
        RakireRoom s = proposer();
        assertCode(() -> salons.accepter(awa.getId(), s.getId()), ErrorCode.NOT_FOUND);

        jdbc.update("update rakire_rooms set invitation_expires_at = ? where id = ?",
                java.sql.Timestamp.from(Instant.now().minus(1, ChronoUnit.MINUTES)), s.getId());
        assertCode(() -> salons.accepter(kouka.getId(), s.getId()), ErrorCode.ROOM_INVITATION_CLOSED);
    }

    @Test
    @DisplayName("Le silence ne vaut pas accord : l'invitation expire")
    void expiration() {
        RakireRoom s = proposer();
        jdbc.update("update rakire_rooms set invitation_expires_at = ? where id = ?",
                java.sql.Timestamp.from(Instant.now().minus(1, ChronoUnit.MINUTES)), s.getId());
        etapes.expirerLesInvitations();
        assertThat(statut(s)).isEqualTo(RakireRoomStatus.EXPIRED);
    }

    // ------------------------------------------------------------------ modération

    @Test
    @DisplayName("Un seul modérateur, de la plateforme, jamais un hôte ; pas d'ouverture sans lui")
    void moderateur() {
        RakireRoom s = proposer();
        salons.accepter(kouka.getId(), s.getId());

        assertCode(() -> salons.ouvrir(moderateur.getId(), s.getId()), ErrorCode.NOT_FOUND);
        assertCode(() -> salons.prendreEnCharge(awa.getId(), s.getId()), ErrorCode.FORBIDDEN);

        salons.prendreEnCharge(moderateur.getId(), s.getId());
        User autre = TestUsers.moderator(users);
        assertCode(() -> salons.prendreEnCharge(autre.getId(), s.getId()), ErrorCode.ROOM_ALREADY_MODERATED);

        salons.ouvrir(moderateur.getId(), s.getId());
        assertThat(statut(s)).isEqualTo(RakireRoomStatus.LIVE);

        // N'importe quel modérateur de la plateforme peut arrêter un salon qui dérape.
        salons.clore(autre.getId(), s.getId());
        assertThat(statut(s)).isEqualTo(RakireRoomStatus.ENDED);
    }

    // ------------------------------------------------------------------ accès

    @Test
    @DisplayName("Jetons : hôtes et modérateur en coulisses, spectateurs une fois ouvert, droits du rôle")
    void jetons() throws Exception {
        RakireRoom s = pret();
        User spectateur = TestUsers.active(users);

        assertCode(() -> salons.rejoindre(spectateur.getId(), s.getId()), ErrorCode.ROOM_NOT_OPEN);
        Map<String, Object> hote = droits(salons.rejoindre(awa.getId(), s.getId()));
        assertThat(hote).containsEntry("canPublish", true).containsEntry("canPublishData", false)
                .containsEntry("room", "rakire-room-" + s.getId()).doesNotContainKey("roomAdmin");
        assertThat(droits(salons.rejoindre(moderateur.getId(), s.getId())))
                .containsEntry("canPublish", true).containsEntry("roomAdmin", true);

        salons.ouvrir(moderateur.getId(), s.getId());
        RakireRoomService.Acces acces = salons.rejoindre(spectateur.getId(), s.getId());
        assertThat(acces.role()).isEqualTo(LiveKitTokens.Role.VIEWER);
        assertThat(droits(acces)).containsEntry("canPublish", false).containsEntry("canSubscribe", true);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> droits(RakireRoomService.Acces acces) throws Exception {
        SignedJWT jeton = SignedJWT.parse(acces.jeton());
        assertThat(jeton.verify(new MACVerifier(SECRET.getBytes(StandardCharsets.UTF_8))))
                .as("signé avec le secret LiveKit").isTrue();
        assertThat(jeton.getJWTClaimsSet().getIssuer()).isEqualTo("cle-de-test");
        // R46 : rien, dans le jeton, ne dit de quel côté se tient la personne.
        assertThat(jeton.getPayload().toString()).doesNotContainIgnoringCase("camp")
                .doesNotContainIgnoringCase("side");
        return (Map<String, Object>) jeton.getJWTClaimsSet().getClaim("video");
    }

    // ------------------------------------------------------------------ suspension

    @Test
    @DisplayName("Suspendre l'alliance retire ses salons sur-le-champ, avec un message neutre")
    void suspension() {
        RakireRoom enAttente = proposer();
        User tiers = hote();
        RakireRoom enCours = salons.proposer(tiers.getId(), kouka.getId(), alliance.getId(), null, null);
        salons.accepter(kouka.getId(), enCours.getId());
        salons.prendreEnCharge(moderateur.getId(), enCours.getId());
        salons.ouvrir(moderateur.getId(), enCours.getId());

        gouvernance.suspendre(moderateur.getId(), alliance.getId(), "Motif de test");

        assertThat(statut(enAttente)).isEqualTo(RakireRoomStatus.CANCELLED);
        assertThat(statut(enCours)).isEqualTo(RakireRoomStatus.ENDED);
        assertThat(notifications.findAll().stream()
                .filter(n -> n.getType() == NotificationType.ROOM_WITHDRAWN)
                .filter(n -> n.getTargetId().equals(enCours.getId())))
                .as("hôtes et modérateur, sans motif ni groupe")
                .hasSize(3)
                .allSatisfy(n -> assertThat(n.getData()).isNullOrEmpty());
    }

    // ------------------------------------------------------------------ R46

    @Test
    @DisplayName("R46 : aucune colonne des salons ne peut recevoir un camp")
    void aucuneColonneDeCamp() {
        List<String> colonnes = jdbc.queryForList(
                "select column_name from information_schema.columns where table_name = 'rakire_rooms'",
                String.class);
        assertThat(colonnes).isNotEmpty().noneMatch(c ->
                c.matches("(?i).*(camp|side|cote|group|ethn|appart|belong|team).*"));
    }

    private static void assertCode(ThrowableAssert.ThrowingCallable appel, ErrorCode code) {
        assertThatThrownBy(appel)
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(code);
    }
}
