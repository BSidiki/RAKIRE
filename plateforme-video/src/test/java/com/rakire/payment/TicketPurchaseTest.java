package com.rakire.payment;

import com.rakire.domain.common.City;
import com.rakire.domain.enums.MobileMoneyProvider;
import com.rakire.domain.enums.TicketStatus;
import com.rakire.domain.event.Event;
import com.rakire.domain.event.Ticket;
import com.rakire.domain.event.TicketType;
import com.rakire.domain.monetization.Payment;
import com.rakire.domain.user.User;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.CityRepository;
import com.rakire.repository.TicketTypeRepository;
import com.rakire.repository.UserRepository;
import com.rakire.service.EventService;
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

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * L'achat de billets, de la réservation à l'émission.
 *
 * <p>Réutilise la passerelle de test de {@link PaymentServiceTest} : le contexte Spring est
 * partagé entre les deux classes, qui déclarent les mêmes propriétés.
 */
@SpringBootTest
@Import({PostgresTestcontainer.class, PaymentServiceTest.PasserelleDeTest.class})
class TicketPurchaseTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @Autowired
    PaymentService paiements;

    @Autowired
    PaymentExpiryJob expiration;

    @Autowired
    PayoutService retraits;

    @Autowired
    EventService evenements;

    @Autowired
    TicketTypeRepository tarifs;

    @Autowired
    CityRepository cities;

    @Autowired
    UserRepository users;

    private User organisateur;
    private User acheteur;
    private TicketType tarif;

    @BeforeEach
    void setUp() {
        organisateur = TestUsers.active(users);
        acheteur = TestUsers.active(users);
        tarif = tarifDe(evenementAvec(2));
    }

    @Test
    @DisplayName("L'achat réserve la place avant tout prélèvement")
    void reservationImmediate() {
        // Sans réservation au lancement, deux acheteurs partiraient sur la dernière place
        // et le second échouerait APRÈS avoir payé.
        paiements.acheterDesBillets(acheteur.getId(), tarif.getId(), 1,
                MobileMoneyProvider.ORANGE_MONEY, "+22670000001");

        assertThat(relu().getSold()).isEqualTo(1);
    }

    @Test
    @DisplayName("Une salle pleine refuse avant de prendre l'argent")
    void salleComplete() {
        paiements.acheterDesBillets(acheteur.getId(), tarif.getId(), 2,
                MobileMoneyProvider.ORANGE_MONEY, "+22670000001");

        assertThatThrownBy(() -> paiements.acheterDesBillets(TestUsers.active(users).getId(),
                tarif.getId(), 1, MobileMoneyProvider.ORANGE_MONEY, "+22670000002"))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.SOLD_OUT);
    }

    @Test
    @DisplayName("La confirmation émet un billet par place, avec un code unique")
    void emissionDesBillets() {
        Payment paiement = paiements.acheterDesBillets(acheteur.getId(), tarif.getId(), 2,
                MobileMoneyProvider.ORANGE_MONEY, "+22670000001");

        paiements.prendreActe(paiement.getExternalRef(), true);

        List<Ticket> billets = evenements.mesBillets(acheteur.getId());
        assertThat(billets).hasSize(2)
                .allSatisfy(b -> assertThat(b.getStatus()).isEqualTo(TicketStatus.VALID));
        assertThat(billets.stream().map(Ticket::getCode).distinct()).hasSize(2);
    }

    @Test
    @DisplayName("Un callback rejoué n'émet pas de billets en double")
    void rejeuSansDoublon() {
        Payment paiement = paiements.acheterDesBillets(acheteur.getId(), tarif.getId(), 1,
                MobileMoneyProvider.ORANGE_MONEY, "+22670000001");

        paiements.prendreActe(paiement.getExternalRef(), true);
        paiements.prendreActe(paiement.getExternalRef(), true);

        assertThat(evenements.mesBillets(acheteur.getId())).hasSize(1);
    }

    @Test
    @DisplayName("Un paiement échoué rend la place")
    void echecRendLaPlace() {
        // Sinon une salle afficherait complet à cause de tentatives abandonnées.
        Payment paiement = paiements.acheterDesBillets(acheteur.getId(), tarif.getId(), 2,
                MobileMoneyProvider.ORANGE_MONEY, "+22670000001");

        paiements.prendreActe(paiement.getExternalRef(), false);

        assertThat(relu().getSold()).isZero();
        assertThat(evenements.mesBillets(acheteur.getId())).isEmpty();
    }

    @Test
    @DisplayName("Une tentative abandonnée finit par rendre sa place")
    void expirationRendLaPlace() {
        // L'utilisateur ferme l'application sans valider : l'opérateur ne rappellera
        // jamais pour dire qu'il ne rappellera pas.
        paiements.acheterDesBillets(acheteur.getId(), tarif.getId(), 2,
                MobileMoneyProvider.ORANGE_MONEY, "+22670000001");
        assertThat(relu().getSold()).isEqualTo(2);

        vieillirLesPaiements();
        expiration.expirer();

        assertThat(relu().getSold()).isZero();
    }

    @Test
    @DisplayName("Annuler l'événement rembourse chaque acheteur une fois")
    void annulationRembourse() {
        // Par paiement et non par billet : qui a pris deux places a payé une fois.
        Payment paiement = paiements.acheterDesBillets(acheteur.getId(), tarif.getId(), 2,
                MobileMoneyProvider.ORANGE_MONEY, "+22670000001");
        paiements.prendreActe(paiement.getExternalRef(), true);

        evenements.annuler(organisateur.getId(), tarif.getEvent().getId());

        assertThat(retraits.mesRetraits(acheteur.getId()))
                .singleElement()
                .satisfies(r -> assertThat(r.getAmountXof()).isEqualTo(paiement.getAmountXof()));
    }

    @Test
    @DisplayName("Un événement sans billet vendu ne rembourse rien")
    void annulationSansVente() {
        evenements.annuler(organisateur.getId(), tarif.getEvent().getId());

        assertThat(retraits.mesRetraits(acheteur.getId())).isEmpty();
    }

    @Test
    @DisplayName("Une quantité nulle ou négative est refusée")
    void quantiteInvalide() {
        assertThatThrownBy(() -> paiements.acheterDesBillets(acheteur.getId(), tarif.getId(), 0,
                MobileMoneyProvider.ORANGE_MONEY, "+22670000001"))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.VALIDATION);
    }

    // ------------------------------------------------------------------

    @Autowired
    org.springframework.jdbc.core.JdbcTemplate jdbc;

    /** Recule la date des paiements en attente, pour que le job les trouve périmés. */
    private void vieillirLesPaiements() {
        jdbc.update("update payments set created_at = now() - interval '1 day' "
                + "where status = cast('PENDING' as payment_status)");
    }

    private TicketType relu() {
        return tarifs.findById(tarif.getId()).orElseThrow();
    }

    private TicketType tarifDe(Event evenement) {
        return evenements.tarifsDe(evenement.getId()).get(0);
    }

    private Event evenementAvec(int places) {
        City ville = new City();
        ville.setName("Ville " + UUID.randomUUID());
        ville.setCountryCode("BF");
        City enregistree = cities.save(ville);

        Event evenement = evenements.creer(organisateur.getId(), "Concert " + UUID.randomUUID(),
                null, "Maison du peuple", enregistree.getId(),
                Instant.now().plus(10, ChronoUnit.DAYS), null, null,
                List.of(new EventService.TarifDemande("Standard", 2000, places)));
        evenements.publier(organisateur.getId(), evenement.getId());
        return evenement;
    }
}
