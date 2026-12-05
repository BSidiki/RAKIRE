package com.rakire.service;

import com.rakire.domain.common.City;
import com.rakire.domain.enums.EventStatus;
import com.rakire.domain.enums.TicketStatus;
import com.rakire.domain.event.Event;
import com.rakire.domain.event.Ticket;
import com.rakire.domain.event.TicketType;
import com.rakire.domain.user.User;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.CityRepository;
import com.rakire.repository.TicketRepository;
import com.rakire.repository.UserRepository;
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

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Création, publication, annulation d'un événement, et contrôle des billets. */
@SpringBootTest
@Import(PostgresTestcontainer.class)
class EventServiceTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @Autowired
    EventService evenements;

    @Autowired
    TicketRepository billets;

    @Autowired
    CityRepository cities;

    @Autowired
    UserRepository users;

    @Autowired
    JdbcTemplate jdbc;

    private User organisateur;
    private City ville;

    @BeforeEach
    void setUp() {
        organisateur = TestUsers.active(users);
        ville = ville();
    }

    @Test
    @DisplayName("Un événement naît en brouillon, jamais en vente")
    void naitEnBrouillon() {
        // L'organisateur doit pouvoir relire ses tarifs : une erreur de prix sur un
        // événement déjà en vente ne se rattrape qu'en remboursant.
        Event evenement = creer();

        assertThat(evenement.getStatus()).isEqualTo(EventStatus.DRAFT);
        assertThat(evenements.tarifsDe(evenement.getId())).hasSize(2);
    }

    @Test
    @DisplayName("Un événement dans le passé est refusé")
    void datePassee() {
        assertThatThrownBy(() -> evenements.creer(organisateur.getId(), "Concert", null,
                "Maison du peuple", ville.getId(),
                Instant.now().minus(1, ChronoUnit.DAYS), null, null, tarifs()))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.VALIDATION);
    }

    @Test
    @DisplayName("Une fin avant le début est refusée")
    void finAvantDebut() {
        Instant debut = Instant.now().plus(10, ChronoUnit.DAYS);

        assertThatThrownBy(() -> evenements.creer(organisateur.getId(), "Concert", null,
                "Maison du peuple", ville.getId(), debut, debut.minusSeconds(3600), null, tarifs()))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.VALIDATION);
    }

    @Test
    @DisplayName("Un événement sans tarif est refusé")
    void sansTarif() {
        assertThatThrownBy(() -> evenements.creer(organisateur.getId(), "Concert", null,
                "Maison du peuple", ville.getId(),
                Instant.now().plus(10, ChronoUnit.DAYS), null, null, List.of()))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.VALIDATION);
    }

    @Test
    @DisplayName("Publier met en vente, et un tiers ne le peut pas")
    void publier() {
        Event evenement = creer();
        User tiers = TestUsers.active(users);

        assertThatThrownBy(() -> evenements.publier(tiers.getId(), evenement.getId()))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.NOT_FOUND);

        assertThat(evenements.publier(organisateur.getId(), evenement.getId()).getStatus())
                .isEqualTo(EventStatus.PUBLISHED);
    }

    @Test
    @DisplayName("Seuls les événements publiés et à venir sont listés")
    void listePubliqueFiltree() {
        Event brouillon = creer();
        Event publie = creer();
        evenements.publier(organisateur.getId(), publie.getId());

        List<UUID> ids = evenements.aVenir(ville.getId(), null, null, 50).items()
                .stream().map(Event::getId).toList();

        assertThat(ids).contains(publie.getId()).doesNotContain(brouillon.getId());
    }

    @Test
    @DisplayName("Annuler invalide les billets déjà vendus")
    void annulationInvalideLesBillets() {
        // Laisser entrer avec le billet d'un événement annulé serait pire que de
        // rembourser en retard.
        Event evenement = creer();
        evenements.publier(organisateur.getId(), evenement.getId());
        Ticket billet = billetVendu(evenement, TestUsers.active(users));

        evenements.annuler(organisateur.getId(), evenement.getId());

        assertThat(billets.findById(billet.getId()).orElseThrow().getStatus())
                .isEqualTo(TicketStatus.CANCELLED);
    }

    @Test
    @DisplayName("Un billet ne se valide qu'une fois")
    void billetValideUneSeuleFois() {
        // Accepter un second passage laisserait entrer deux personnes avec la même
        // capture d'écran.
        Event evenement = creer();
        evenements.publier(organisateur.getId(), evenement.getId());
        Ticket billet = billetVendu(evenement, TestUsers.active(users));

        assertThat(evenements.valider(organisateur.getId(), billet.getCode()).getStatus())
                .isEqualTo(TicketStatus.USED);

        assertThatThrownBy(() -> evenements.valider(organisateur.getId(), billet.getCode()))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.VALIDATION);
    }

    @Test
    @DisplayName("Un organisateur ne valide pas les billets d'un autre")
    void validationReserveeALorganisateur() {
        Event evenement = creer();
        evenements.publier(organisateur.getId(), evenement.getId());
        Ticket billet = billetVendu(evenement, TestUsers.active(users));
        User autreOrganisateur = TestUsers.active(users);

        assertThatThrownBy(() -> evenements.valider(autreOrganisateur.getId(), billet.getCode()))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    @DisplayName("Un code inconnu ne révèle rien")
    void codeInconnu() {
        assertThatThrownBy(() -> evenements.valider(organisateur.getId(), "code-invente"))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    @DisplayName("Mes billets ne montrent que les miens")
    void mesBillets() {
        Event evenement = creer();
        User acheteur = TestUsers.active(users);
        User autre = TestUsers.active(users);
        Ticket mien = billetVendu(evenement, acheteur);
        billetVendu(evenement, autre);

        assertThat(evenements.mesBillets(acheteur.getId()))
                .extracting(Ticket::getId)
                .containsExactly(mien.getId());
    }

    // ------------------------------------------------------------------

    private Event creer() {
        return evenements.creer(organisateur.getId(), "Concert " + UUID.randomUUID(),
                "Une belle soirée", "Maison du peuple", ville.getId(),
                Instant.now().plus(10, ChronoUnit.DAYS), null, null, tarifs());
    }

    private static List<EventService.TarifDemande> tarifs() {
        return List.of(new EventService.TarifDemande("Standard", 2000, 100),
                new EventService.TarifDemande("VIP", 10000, 20));
    }

    /**
     * Fabrique un billet vendu.
     *
     * <p>Le paiement est inséré directement : {@code tickets.payment_id} est obligatoire, et
     * la mutation d'achat appartient au module Mobile Money, pas encore branché (R37).
     */
    private Ticket billetVendu(Event evenement, User acheteur) {
        TicketType type = evenements.tarifsDe(evenement.getId()).get(0);
        UUID paiementId = UUID.randomUUID();
        jdbc.update("""
                insert into payments (id, user_id, purpose, ticket_type_id, quantity,
                                      amount_xof, provider, status)
                values (?, ?, cast('TICKET' as payment_purpose), ?, 1, ?, 'TEST',
                        cast('SUCCESS' as payment_status))
                """, paiementId, acheteur.getId(), type.getId(), type.getPriceXof());

        UUID billetId = UUID.randomUUID();
        String code = "billet-" + UUID.randomUUID();
        jdbc.update("""
                insert into tickets (id, ticket_type_id, buyer_id, payment_id, code)
                values (?, ?, ?, ?, ?)
                """, billetId, type.getId(), acheteur.getId(), paiementId, code);
        return billets.findById(billetId).orElseThrow();
    }

    private City ville() {
        City c = new City();
        c.setName("Ville " + UUID.randomUUID());
        c.setCountryCode("BF");
        return cities.save(c);
    }
}
