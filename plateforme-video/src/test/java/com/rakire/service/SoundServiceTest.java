package com.rakire.service;

import com.rakire.domain.enums.SoundSource;
import com.rakire.domain.sound.Sound;
import com.rakire.domain.user.User;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.SoundRepository;
import com.rakire.repository.UserRepository;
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

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Tendances, recherche et renommage des sons. */
@SpringBootTest
@Import(PostgresTestcontainer.class)
class SoundServiceTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @Autowired
    SoundService sons;

    @Autowired
    SoundRepository depot;

    @Autowired
    UserRepository users;

    @Test
    @DisplayName("Les tendances classent par nombre de reprises")
    void tendancesClassees() {
        User auteur = TestUsers.active(users);
        Sound rare = son(auteur, "Rare " + UUID.randomUUID(), 1);
        Sound repris = son(auteur, "Repris " + UUID.randomUUID(), 500);

        List<UUID> ordre = ids(sons.tendances(null, 50));

        assertThat(ordre.indexOf(repris.getId())).isLessThan(ordre.indexOf(rare.getId()));
    }

    @Test
    @DisplayName("La pagination ne renvoie pas deux fois le même son")
    void paginationCoherente() {
        User auteur = TestUsers.active(users);
        for (int i = 0; i < 5; i++) {
            son(auteur, "Son " + UUID.randomUUID(), 1000 + i);
        }

        SoundService.Page premiere = sons.tendances(null, 2);
        assertThat(premiere.hasMore()).isTrue();

        String[] parties = com.rakire.graphql.Cursors.decode(premiere.nextCursor(), 2);
        SoundService.Page seconde = sons.tendances(
                new SoundService.UseCursor(Integer.parseInt(parties[0]), UUID.fromString(parties[1])), 2);

        assertThat(ids(seconde)).doesNotContainAnyElementsOf(ids(premiere));
    }

    @Test
    @DisplayName("La recherche trouve par préfixe de titre, sans tenir compte de la casse")
    void recherche() {
        User auteur = TestUsers.active(users);
        String titre = "Balafon " + UUID.randomUUID();
        Sound cible = son(auteur, titre, 3);

        assertThat(ids(sons.rechercher("balafon", null, 20))).contains(cible.getId());
    }

    @Test
    @DisplayName("Un terme trop court ne déclenche pas de recherche")
    void rechercheTropCourte() {
        // Sinon chaque frappe imposerait un parcours complet de la table.
        assertThat(sons.rechercher("a", null, 20).items()).isEmpty();
        assertThat(sons.rechercher("", null, 20).items()).isEmpty();
    }

    @Test
    @DisplayName("Le propriétaire renomme son son original")
    void renommer() {
        User auteur = TestUsers.active(users);
        Sound son = son(auteur, "Titre d'origine", 1);

        assertThat(sons.renommer(auteur.getId(), son.getId(), "Mon nouveau titre").getTitle())
                .isEqualTo("Mon nouveau titre");
    }

    @Test
    @DisplayName("Un tiers ne peut pas renommer, et ne l'apprend pas")
    void tiersRefuse() {
        User auteur = TestUsers.active(users);
        User tiers = TestUsers.active(users);
        Sound son = son(auteur, "Pas touche", 1);

        assertThatThrownBy(() -> sons.renommer(tiers.getId(), son.getId(), "Volé"))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .as("même code qu'un son inexistant : ne pas révéler qui possède quoi")
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    @DisplayName("Un son sous licence ne se renomme pas")
    void licenceNonRenommable() {
        // Son titre vient du contrat, pas de l'application.
        User auteur = TestUsers.active(users);
        Sound son = son(auteur, "Morceau sous licence", 1);
        son.setSource(SoundSource.LICENSED);
        depot.save(son);

        assertThatThrownBy(() -> sons.renommer(auteur.getId(), son.getId(), "Autre titre"))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.VALIDATION);
    }

    @Test
    @DisplayName("Un titre vide est refusé")
    void titreVideRefuse() {
        User auteur = TestUsers.active(users);
        Sound son = son(auteur, "Titre", 1);

        assertThatThrownBy(() -> sons.renommer(auteur.getId(), son.getId(), "   "))
                .isInstanceOf(ApiException.class);
    }

    @Test
    @DisplayName("Le compteur de reprises ne descend jamais sous zéro")
    void compteurJamaisNegatif() {
        // Le compteur est dénormalisé : une suppression rejouée ne doit pas le fausser
        // durablement, ni sortir le son des tendances par le bas.
        User auteur = TestUsers.active(users);
        Sound son = son(auteur, "Son " + UUID.randomUUID(), 1);

        sons.ajusterReprises(son.getId(), -1);
        sons.ajusterReprises(son.getId(), -1);

        assertThat(depot.findById(son.getId()).orElseThrow().getUseCount()).isZero();
    }

    // ------------------------------------------------------------------

    private static List<UUID> ids(SoundService.Page page) {
        return page.items().stream().map(Sound::getId).toList();
    }

    private Sound son(User proprietaire, String titre, int reprises) {
        Sound son = new Sound();
        son.setOwner(proprietaire);
        son.setTitle(titre);
        son.setAudioKey("videos/" + UUID.randomUUID() + "/son.m4a");
        son.setDurationMs(15_000);
        son.setSource(SoundSource.ORIGINAL);
        son.setUseCount(reprises);
        return depot.save(son);
    }
}
