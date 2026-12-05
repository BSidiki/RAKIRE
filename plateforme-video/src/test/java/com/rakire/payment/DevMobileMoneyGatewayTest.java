package com.rakire.payment;

import com.rakire.domain.enums.MobileMoneyProvider;
import com.rakire.domain.enums.PaymentStatus;
import com.rakire.domain.enums.PayoutStatus;
import com.rakire.domain.monetization.CoinPackage;
import com.rakire.domain.monetization.Payment;
import com.rakire.domain.monetization.Payout;
import com.rakire.domain.monetization.Wallet;
import com.rakire.domain.user.User;
import com.rakire.repository.CoinPackageRepository;
import com.rakire.repository.PaymentRepository;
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
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * L'opérateur simulé du profil {@code dev} : il rappelle tout seul, par le vrai callback
 * HTTP et avec le secret, comme le ferait un opérateur. L'essai traverse donc la même porte
 * qu'en production.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({PostgresTestcontainer.class, DevMobileMoneyGatewayTest.OperateurSimule.class})
class DevMobileMoneyGatewayTest {

    @DynamicPropertySource
    static void proprietes(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
        registry.add("app.payment.callback-secret", () -> "secret-de-test-des-rappels");
    }

    /** Le bean du profil dev, instancié ici sans activer tout le profil. */
    @TestConfiguration(proxyBeanMethods = false)
    static class OperateurSimule {
        @Bean
        @Primary
        MobileMoneyGateway operateurSimule(PaymentProperties properties, Environment environnement) {
            return new DevMobileMoneyGateway(properties, environnement, Duration.ofMillis(300));
        }
    }

    @Autowired
    PaymentService paiements;

    @Autowired
    PayoutService retraits;

    @Autowired
    PayoutJob job;

    @Autowired
    PaymentRepository payments;

    @Autowired
    PayoutRepository payouts;

    @Autowired
    CoinPackageRepository packages;

    @Autowired
    WalletRepository wallets;

    @Autowired
    UserRepository users;

    @Autowired
    JdbcTemplate jdbc;

    private User acheteur;
    private CoinPackage lot;

    @BeforeEach
    void setUp() {
        acheteur = TestUsers.active(users);
        lot = new CoinPackage();
        lot.setCoins(500);
        lot.setPriceXof(1000);
        lot.setActive(true);
        lot = packages.save(lot);
    }

    @Test
    @DisplayName("Un achat est validé tout seul quelques instants plus tard, et crédite les pièces")
    void achatValide() {
        Payment paiement = paiements.acheterDesPieces(acheteur.getId(), lot.getId(),
                MobileMoneyProvider.ORANGE_MONEY, "+22670000000");
        assertThat(paiement.getStatus()).isEqualTo(PaymentStatus.PENDING);

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertThat(payments.findById(paiement.getId()).orElseThrow().getStatus())
                        .isEqualTo(PaymentStatus.SUCCESS));
        assertThat(wallets.findById(acheteur.getId()).map(Wallet::getCoinBalance)).contains(500L);
    }

    @Test
    @DisplayName("Un numéro finissant par 99 simule un refus : rien n'est crédité")
    void achatRefuse() {
        Payment paiement = paiements.acheterDesPieces(acheteur.getId(), lot.getId(),
                MobileMoneyProvider.MOOV_MONEY, "+22670000099");

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertThat(payments.findById(paiement.getId()).orElseThrow().getStatus())
                        .isEqualTo(PaymentStatus.FAILED));
        assertThat(wallets.findById(acheteur.getId()).map(Wallet::getCoinBalance).orElse(0L)).isZero();
    }

    @Test
    @DisplayName("Un retrait engagé est versé tout seul")
    void retraitVerse() {
        jdbc.update("insert into wallets (user_id, coin_balance, earnings_xof) values (?, 0, ?)",
                acheteur.getId(), 20_000);
        Payout retrait = retraits.demander(acheteur.getId(), 10_000,
                MobileMoneyProvider.ORANGE_MONEY, "+22670000000");
        job.engager();

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertThat(payouts.findById(retrait.getId()).orElseThrow().getStatus())
                        .isEqualTo(PayoutStatus.PAID));
    }
}
