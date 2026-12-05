package com.rakire.service;

import com.rakire.domain.user.User;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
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

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Abonnements et blocages, contre une vraie base : les compteurs dénormalisés et
 * l'idempotence reposent sur des garanties de PostgreSQL (clé primaire, incrément SQL)
 * qu'un doublure ne reproduirait pas.
 */
@SpringBootTest
@Import(PostgresTestcontainer.class)
class UserServiceTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @Autowired
    UserService userService;

    @Autowired
    UserRepository users;

    @Test
    @DisplayName("S'abonner deux fois ne compte qu'un abonné")
    void abonnementIdempotent() {
        // Cas banal sur une connexion lente : l'utilisateur ne voit pas le retour et
        // appuie une seconde fois.
        User moi = TestUsers.active(users);
        User cible = TestUsers.active(users);

        userService.follow(moi.getId(), cible.getId());
        userService.follow(moi.getId(), cible.getId());

        assertThat(compteurs(cible.getId()).followerCount()).isEqualTo(1);
        assertThat(compteurs(moi.getId()).followingCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("La mutation renvoie le compteur à jour, pas celui d'avant")
    void renvoieLeCompteurAJour() {
        User moi = TestUsers.active(users);
        User cible = TestUsers.active(users);

        User retour = userService.follow(moi.getId(), cible.getId());

        assertThat(retour.getFollowerCount())
                .as("un UPDATE en JPQL ne rafraîchit pas les entités déjà chargées en session")
                .isEqualTo(1);
    }

    @Test
    @DisplayName("Se désabonner deux fois ne rend pas le compteur négatif")
    void desabonnementIdempotent() {
        User moi = TestUsers.active(users);
        User cible = TestUsers.active(users);

        userService.follow(moi.getId(), cible.getId());
        userService.unfollow(moi.getId(), cible.getId());
        userService.unfollow(moi.getId(), cible.getId());

        assertThat(compteurs(cible.getId()).followerCount()).isZero();
        assertThat(compteurs(moi.getId()).followingCount()).isZero();
    }

    @Test
    @DisplayName("Bloquer supprime les abonnements dans les deux sens")
    void blocageSupprimeLesAbonnements() {
        User moi = TestUsers.active(users);
        User autre = TestUsers.active(users);

        userService.follow(moi.getId(), autre.getId());
        userService.follow(autre.getId(), moi.getId());

        userService.block(moi.getId(), autre.getId());

        assertThat(compteurs(moi.getId()).followerCount()).isZero();
        assertThat(compteurs(moi.getId()).followingCount()).isZero();
        assertThat(compteurs(autre.getId()).followerCount()).isZero();
        assertThat(compteurs(autre.getId()).followingCount()).isZero();
    }

    @Test
    @DisplayName("Bloquer deux fois ne décrémente pas deux fois")
    void blocageIdempotent() {
        User moi = TestUsers.active(users);
        User autre = TestUsers.active(users);
        userService.follow(autre.getId(), moi.getId());

        userService.block(moi.getId(), autre.getId());
        userService.block(moi.getId(), autre.getId());

        assertThat(compteurs(moi.getId()).followerCount()).isZero();
    }

    @Test
    @DisplayName("On ne peut pas s'abonner à quelqu'un qu'on a bloqué")
    void blocageEmpecheLAbonnement() {
        User moi = TestUsers.active(users);
        User autre = TestUsers.active(users);
        userService.block(moi.getId(), autre.getId());

        assertThatThrownBy(() -> userService.follow(moi.getId(), autre.getId()))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.USER_BLOCKED);
    }

    @Test
    @DisplayName("La personne bloquée ne peut pas non plus s'abonner")
    void blocageEmpecheLAbonnementInverse() {
        User moi = TestUsers.active(users);
        User autre = TestUsers.active(users);
        userService.block(moi.getId(), autre.getId());

        // Le blocage doit valoir dans les deux sens, sinon il suffirait de se faire
        // bloquer pour continuer à suivre.
        assertThatThrownBy(() -> userService.follow(autre.getId(), moi.getId()))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.USER_BLOCKED);
    }

    @Test
    @DisplayName("Débloquer ne rétablit pas les abonnements supprimés")
    void deblocageNeRetablitRien() {
        User moi = TestUsers.active(users);
        User autre = TestUsers.active(users);
        userService.follow(moi.getId(), autre.getId());

        userService.block(moi.getId(), autre.getId());
        userService.unblock(moi.getId(), autre.getId());

        assertThat(compteurs(autre.getId()).followerCount()).isZero();
    }

    @Test
    @DisplayName("On ne s'abonne pas à soi-même")
    void pasDAbonnementASoiMeme() {
        User moi = TestUsers.active(users);

        assertThatThrownBy(() -> userService.follow(moi.getId(), moi.getId()))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.SELF_ACTION);
    }

    private record Compteurs(int followerCount, int followingCount) {}

    private Compteurs compteurs(UUID id) {
        User u = users.findById(id).orElseThrow();
        return new Compteurs(u.getFollowerCount(), u.getFollowingCount());
    }
}
