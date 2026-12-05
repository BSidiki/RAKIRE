package com.rakire.service;

import com.rakire.domain.common.City;
import com.rakire.domain.event.Event;
import com.rakire.domain.user.User;
import com.rakire.repository.CityRepository;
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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Qui voit un brouillon, et comment un organisateur retrouve ses événements.
 *
 * <p>Deux défauts corrigés : un brouillon était lisible de tous par son identifiant, et
 * aucun moyen ne permettait à son organisateur de le retrouver une fois quitté.
 */
@SpringBootTest
@Import(PostgresTestcontainer.class)
class EventVisibilityTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @Autowired
    EventService evenements;

    @Autowired
    CityRepository cities;

    @Autowired
    UserRepository users;

    private User organisateur;
    private City ville;

    @BeforeEach
    void setUp() {
        organisateur = TestUsers.active(users);
        City c = new City();
        c.setName("Ville " + UUID.randomUUID());
        c.setCountryCode("BF");
        ville = cities.save(c);
    }

    @Test
    @DisplayName("Un brouillon n'est visible que de son organisateur")
    void brouillon() {
        Event brouillon = creer("Concert");

        assertThat(evenements.parId(brouillon.getId(), organisateur.getId())).isNotNull();
        assertThat(evenements.parId(brouillon.getId(), null)).isNull();
        assertThat(evenements.parId(brouillon.getId(), TestUsers.active(users).getId())).isNull();
    }

    @Test
    @DisplayName("Publié, il est visible de tous")
    void publie() {
        Event e = creer("Concert");
        evenements.publier(organisateur.getId(), e.getId());

        assertThat(evenements.parId(e.getId(), null)).isNotNull();
    }

    @Test
    @DisplayName("Mes événements : brouillons compris, les miens seulement, du plus récent au plus ancien")
    void mesEvenements() {
        Event premier = creer("Premier");
        Event second = creer("Second");
        evenements.publier(organisateur.getId(), second.getId());
        creerPour(TestUsers.active(users), "Pas à moi");

        List<UUID> ids = evenements.mesEvenements(organisateur.getId(), null, null, 20)
                .items().stream().map(Event::getId).toList();

        assertThat(ids).containsExactly(second.getId(), premier.getId());
    }

    @Test
    @DisplayName("Mes événements se parcourent page par page, sans doublon ni oubli")
    void pagination() {
        for (int i = 0; i < 5; i++) {
            creer("Événement " + i);
        }
        EventService.Page p1 = evenements.mesEvenements(organisateur.getId(), null, null, 2);
        assertThat(p1.hasMore()).isTrue();

        List<UUID> tous = new ArrayList<>(p1.items().stream().map(Event::getId).toList());
        String curseur = p1.nextCursor();
        while (curseur != null) {
            String[] parties = com.rakire.graphql.Cursors.decode(curseur, 2);
            EventService.Page p = evenements.mesEvenements(organisateur.getId(),
                    Instant.parse(parties[0]), UUID.fromString(parties[1]), 2);
            tous.addAll(p.items().stream().map(Event::getId).toList());
            curseur = p.nextCursor();
        }
        assertThat(tous).hasSize(5).doesNotHaveDuplicates();
    }

    private Event creer(String titre) {
        return creerPour(organisateur, titre);
    }

    private Event creerPour(User qui, String titre) {
        return evenements.creer(qui.getId(), titre, null, "Maison du peuple", ville.getId(),
                Instant.now().plus(Duration.ofDays(7)), null, null,
                List.of(new EventService.TarifDemande("Entrée", 2000, 100)));
    }
}
