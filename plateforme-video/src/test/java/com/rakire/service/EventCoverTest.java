package com.rakire.service;

import com.rakire.domain.common.City;
import com.rakire.domain.event.Event;
import com.rakire.domain.user.User;
import com.rakire.repository.CityRepository;
import com.rakire.repository.UserRepository;
import com.rakire.storage.UploadService;
import com.rakire.storage.UploadUsage;
import com.rakire.support.PostgresTestcontainer;
import com.rakire.support.TestSecrets;
import com.rakire.support.TestUsers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * L'affiche d'un événement est publiée, et c'est la clé publiée qui est gardée.
 *
 * <p>Avant, la clé du fichier brut — resté dans le bucket privé — était enregistrée telle
 * quelle, et l'adresse publique construite dessus ne menait nulle part : l'affiche ne
 * s'affichait jamais. La copie elle-même est couverte par {@code PublishValidationTest}.
 */
@SpringBootTest
@Import(PostgresTestcontainer.class)
class EventCoverTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @MockitoBean
    UploadService uploads;

    @Autowired
    EventService evenements;

    @Autowired
    CityRepository cities;

    @Autowired
    UserRepository users;

    @Test
    @DisplayName("L'affiche passe par la publication, et la clé publique est enregistrée")
    void affichePubliee() {
        User organisateur = TestUsers.active(users);
        City c = new City();
        c.setName("Ville " + UUID.randomUUID());
        c.setCountryCode("BF");
        City ville = cities.save(c);
        String brut = "uploads/" + organisateur.getId() + "/event-cover/" + UUID.randomUUID();
        String publiee = "event-covers/" + organisateur.getId() + "/" + UUID.randomUUID();
        when(uploads.publier(organisateur.getId(), UploadUsage.EVENT_COVER, brut))
                .thenReturn(publiee);

        Event e = evenements.creer(organisateur.getId(), "Concert", null, "Maison du peuple",
                ville.getId(), Instant.now().plus(Duration.ofDays(7)), null, "  " + brut + "  ",
                List.of(new EventService.TarifDemande("Entrée", 2000, 100)));

        verify(uploads).publier(organisateur.getId(), UploadUsage.EVENT_COVER, brut);
        assertThat(e.getCoverKey()).isEqualTo(publiee);
    }
}
