package com.rakire.payment;

import com.rakire.domain.enums.MobileMoneyProvider;
import com.rakire.domain.enums.PayoutStatus;
import com.rakire.domain.enums.UserStatus;
import com.rakire.domain.monetization.Payout;
import com.rakire.domain.monetization.Wallet;
import com.rakire.domain.user.User;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.PayoutRepository;
import com.rakire.repository.UserRepository;
import com.rakire.repository.WalletRepository;
import com.rakire.support.PostgresTestcontainer;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Les retraits : le sens où l'argent quitte la plateforme.
 *
 * <p>Ce qui compte ici : la somme est engagée dès la demande, un versement raté la rend, et
 * rien n'est versé deux fois. Une erreur dans ce sens ne se rattrape pas par une écriture
 * inverse — il faudrait redemander l'argent à quelqu'un qui l'a reçu.
 */
@SpringBootTest
@Import({PostgresTestcontainer.class, PaymentServiceTest.PasserelleDeTest.class})
class PayoutServiceTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @Autowired
    PayoutService retraits;

    @Autowired
    PayoutJob job;

    @Autowired
    PayoutRepository depot;

    @Autowired
    WalletRepository wallets;

    @Autowired
    UserRepository users;

    @Autowired
    JdbcTemplate jdbc;

    private User createur;

    @BeforeEach
    void setUp() {
        createur = TestUsers.active(users);
        crediterDesGains(50_000);
    }

    @Test
    @DisplayName("La demande débite les gains sur-le-champ")
    void demandeDebiteImmediatement() {
        // Sans cela, un créateur demanderait trois retraits de tout son solde avant que
        // le premier n'aboutisse.
        Payout retrait = retraits.demander(createur.getId(), 20_000,
                MobileMoneyProvider.ORANGE_MONEY, "+22670000000");

        assertThat(retrait.getStatus()).isEqualTo(PayoutStatus.REQUESTED);
        assertThat(gains()).isEqualTo(30_000);
    }

    @Test
    @DisplayName("On ne retire pas plus que ses gains")
    void gainsInsuffisants() {
        assertThatThrownBy(() -> retraits.demander(createur.getId(), 80_000,
                MobileMoneyProvider.ORANGE_MONEY, "+22670000000"))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.INSUFFICIENT_EARNINGS);

        assertThat(gains()).isEqualTo(50_000);
    }

    @Test
    @DisplayName("Un montant sous le minimum est refusé")
    void sousLeMinimum() {
        // Chaque versement coûte des frais : en dessous d'un seuil, il coûterait plus
        // qu'il ne rapporte au créateur.
        assertThatThrownBy(() -> retraits.demander(createur.getId(), 100,
                MobileMoneyProvider.ORANGE_MONEY, "+22670000000"))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.INSUFFICIENT_EARNINGS);
    }

    @Test
    @DisplayName("Un mineur ne peut pas retirer")
    void mineurRefuse() {
        createur.setBirthDate(LocalDate.now().minusYears(15));
        users.save(createur);

        assertThatThrownBy(() -> retraits.demander(createur.getId(), 20_000,
                MobileMoneyProvider.ORANGE_MONEY, "+22670000000"))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
    }

    @Test
    @DisplayName("Un compte suspendu ne peut pas retirer")
    void compteSuspendu() {
        // Le statut est relu en base : un jeton reste valide un quart d'heure après un
        // bannissement, et ce quart d'heure suffirait à vider un solde.
        createur.setStatus(UserStatus.SUSPENDED);
        users.save(createur);

        assertThatThrownBy(() -> retraits.demander(createur.getId(), 20_000,
                MobileMoneyProvider.ORANGE_MONEY, "+22670000000"))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
    }

    @Test
    @DisplayName("Le job engage le versement auprès de l'opérateur")
    void jobEngage() {
        Payout retrait = retraits.demander(createur.getId(), 20_000,
                MobileMoneyProvider.ORANGE_MONEY, "+22670000000");

        job.engager();

        Payout relu = depot.findById(retrait.getId()).orElseThrow();
        assertThat(relu.getStatus()).isEqualTo(PayoutStatus.PROCESSING);
        assertThat(relu.getExternalRef()).isNotBlank();
    }

    @Test
    @DisplayName("Un versement confirmé est payé, et le rejeu ne change rien")
    void versementConfirme() {
        Payout retrait = engage(20_000);

        retraits.prendreActe(reference(retrait), true);
        retraits.prendreActe(reference(retrait), true);

        assertThat(depot.findById(retrait.getId()).orElseThrow().getStatus())
                .isEqualTo(PayoutStatus.PAID);
        assertThat(gains())
                .as("un rejeu ne doit pas rendre une somme bel et bien versée")
                .isEqualTo(30_000);
    }

    @Test
    @DisplayName("Un versement refusé rend la somme")
    void versementRefuse() {
        Payout retrait = engage(20_000);

        retraits.prendreActe(reference(retrait), false);

        assertThat(depot.findById(retrait.getId()).orElseThrow().getStatus())
                .isEqualTo(PayoutStatus.FAILED);
        assertThat(gains()).isEqualTo(50_000);
    }

    @Test
    @DisplayName("Un refus rejoué ne rend pas la somme deux fois")
    void refusRejoue() {
        // Rendre deux fois créditerait des gains qui n'ont jamais existé.
        Payout retrait = engage(20_000);

        retraits.prendreActe(reference(retrait), false);
        retraits.prendreActe(reference(retrait), false);

        assertThat(gains()).isEqualTo(50_000);
    }

    @Test
    @DisplayName("Un versement déjà engagé n'est pas repris par le job")
    void pasDeDoubleEngagement() {
        // Verser deux fois est l'erreur qu'on ne peut pas rattraper.
        Payout retrait = engage(20_000);
        String premiere = reference(retrait);

        job.engager();

        assertThat(reference(depot.findById(retrait.getId()).orElseThrow())).isEqualTo(premiere);
    }

    // ------------------------------------------------------------------

    private Payout engage(long montant) {
        Payout retrait = retraits.demander(createur.getId(), montant,
                MobileMoneyProvider.ORANGE_MONEY, "+22670000000");
        job.engager();
        return depot.findById(retrait.getId()).orElseThrow();
    }

    private static String reference(Payout retrait) {
        return retrait.getExternalRef();
    }

    private long gains() {
        return wallets.findById(createur.getId()).map(Wallet::getEarningsXof).orElse(0L);
    }

    /** Écriture directe : ouvrir un portefeuille avec un solde n'est pas une opération métier. */
    private void crediterDesGains(long montant) {
        jdbc.update("insert into wallets (user_id, coin_balance, earnings_xof) values (?, 0, ?)",
                createur.getId(), montant);
    }
}
