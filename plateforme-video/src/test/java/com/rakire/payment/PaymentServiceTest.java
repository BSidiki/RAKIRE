package com.rakire.payment;

import com.rakire.domain.enums.MobileMoneyProvider;
import com.rakire.domain.enums.PaymentStatus;
import com.rakire.domain.monetization.CoinPackage;
import com.rakire.domain.monetization.Payment;
import com.rakire.domain.monetization.Wallet;
import com.rakire.domain.user.User;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.CoinPackageRepository;
import com.rakire.repository.LedgerEntryRepository;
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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * L'achat de pièces, de bout en bout.
 *
 * <p>Ce qui compte ici : rien n'est crédité avant le rappel de l'opérateur, et un rappel
 * rejoué ne crédite jamais deux fois. C'est le défaut le plus coûteux que ce module puisse
 * avoir.
 */
@SpringBootTest
@Import({PostgresTestcontainer.class, PaymentServiceTest.PasserelleDeTest.class})
class PaymentServiceTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    /** Passerelle qui rend une référence unique, sans rien appeler. */
    @TestConfiguration(proxyBeanMethods = false)
    static class PasserelleDeTest {
        @Bean
        @Primary
        MobileMoneyGateway passerelle() {
            return new MobileMoneyGateway() {
                @Override
                public Initiation initier(com.rakire.domain.enums.MobileMoneyProvider p,
                                          String telephone, long montant, String reference) {
                    return new Initiation("test-" + UUID.randomUUID(),
                            "Validez sur votre téléphone");
                }

                @Override
                public Initiation verser(com.rakire.domain.enums.MobileMoneyProvider p,
                                         String telephone, long montant, String reference) {
                    return new Initiation("test-versement-" + UUID.randomUUID(),
                            "Versement engagé");
                }
            };
        }
    }

    @Autowired
    PaymentService paiements;

    @Autowired
    CoinPackageRepository packages;

    @Autowired
    WalletRepository wallets;

    @Autowired
    LedgerEntryRepository ledger;

    @Autowired
    UserRepository users;

    private User acheteur;
    private CoinPackage lot;

    @BeforeEach
    void setUp() {
        acheteur = TestUsers.active(users);
        lot = lot(500, 1000);
    }

    @Test
    @DisplayName("L'achat laisse le paiement en attente, sans rien créditer")
    void achatEnAttente() {
        // L'opérateur n'a encore rien confirmé : créditer maintenant reviendrait à offrir
        // des pièces à qui ne validerait jamais sur son téléphone.
        Payment paiement = acheter();

        assertThat(paiement.getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(paiement.getExternalRef()).isNotBlank();
        assertThat(paiement.getInstructions()).isNotBlank();
        assertThat(solde()).isZero();
    }

    @Test
    @DisplayName("La confirmation crédite les pièces et inscrit le mouvement au grand livre")
    void confirmationCredite() {
        Payment paiement = acheter();

        paiements.prendreActe(paiement.getExternalRef(), true);

        assertThat(solde()).isEqualTo(500);
        assertThat(ledger.pageFirst(acheteur.getId(),
                org.springframework.data.domain.PageRequest.of(0, 10)))
                .singleElement()
                .satisfies(ecriture -> {
                    assertThat(ecriture.getCoinsDelta()).isEqualTo(500);
                    assertThat(ecriture.getXofDelta()).isEqualTo(-1000);
                });
    }

    @Test
    @DisplayName("Un callback rejoué ne crédite pas deux fois")
    void callbackRejoue() {
        // Les opérateurs rejouent leurs appels jusqu'à recevoir un accusé de réception.
        Payment paiement = acheter();

        paiements.prendreActe(paiement.getExternalRef(), true);
        paiements.prendreActe(paiement.getExternalRef(), true);
        paiements.prendreActe(paiement.getExternalRef(), true);

        assertThat(solde())
                .as("trois rappels, un seul crédit")
                .isEqualTo(500);
    }

    @Test
    @DisplayName("Un échec ne crédite rien et fige le paiement")
    void echecNeCreditePas() {
        Payment paiement = acheter();

        paiements.prendreActe(paiement.getExternalRef(), false);

        assertThat(solde()).isZero();
        // Un succès annoncé après un échec ne doit pas rouvrir le paiement.
        paiements.prendreActe(paiement.getExternalRef(), true);
        assertThat(solde()).isZero();
    }

    @Test
    @DisplayName("Une référence inconnue est refusée")
    void referenceInconnue() {
        assertThatThrownBy(() -> paiements.prendreActe("reference-inventee", true))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    @DisplayName("Un lot retiré de la vente ne peut plus être acheté")
    void lotInactif() {
        CoinPackage retire = lot(100, 200);
        retire.setActive(false);
        packages.save(retire);

        assertThatThrownBy(() -> paiements.acheterDesPieces(acheteur.getId(), retire.getId(),
                MobileMoneyProvider.ORANGE_MONEY, "+22670000000"))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    @DisplayName("Un paiement ne se consulte que par son payeur")
    void paiementCloisonne() {
        Payment paiement = acheter();
        User curieux = TestUsers.active(users);

        assertThat(paiements.parId(curieux.getId(), paiement.getId())).isNull();
        assertThat(paiements.parId(acheteur.getId(), paiement.getId())).isNotNull();
    }

    // ------------------------------------------------------------------

    @Test
    @DisplayName("Un mineur n'achète pas de pièces")
    void mineur() {
        acheteur.setBirthDate(java.time.LocalDate.now().minusYears(17));
        users.save(acheteur);

        org.assertj.core.api.Assertions.assertThatThrownBy(this::acheter)
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.AGE_RESTRICTED);
    }

    private Payment acheter() {
        return paiements.acheterDesPieces(acheteur.getId(), lot.getId(),
                MobileMoneyProvider.ORANGE_MONEY, "+22670000000");
    }

    private long solde() {
        return wallets.findById(acheteur.getId()).map(Wallet::getCoinBalance).orElse(0L);
    }

    private CoinPackage lot(int pieces, long prix) {
        CoinPackage paquet = new CoinPackage();
        paquet.setCoins(pieces);
        paquet.setPriceXof(prix);
        paquet.setActive(true);
        return packages.save(paquet);
    }
}
