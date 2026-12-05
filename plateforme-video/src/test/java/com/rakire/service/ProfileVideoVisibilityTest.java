package com.rakire.service;

import com.rakire.domain.enums.VideoRejectionReason;
import com.rakire.domain.enums.VideoStatus;
import com.rakire.domain.enums.VideoVisibility;
import com.rakire.domain.user.User;
import com.rakire.domain.video.Video;
import com.rakire.repository.UserRepository;
import com.rakire.repository.VideoRepository;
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

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Qui voit quoi sur le profil de quelqu'un.
 *
 * <p>C'est la question qui compte : se tromper ici ne produit pas un affichage bancal mais
 * une fuite — des vidéos privées offertes à tout le monde. Chaque cas est donc vérifié
 * contre une vraie base, pas contre une doublure qui confirmerait ce qu'on croit.
 */
@SpringBootTest
@Import(PostgresTestcontainer.class)
class ProfileVideoVisibilityTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @Autowired
    ProfileVideoService profils;

    @Autowired
    UserService utilisateurs;

    @Autowired
    VideoRepository videos;

    @Autowired
    UserRepository users;

    private User auteur;
    private Video publique;
    private Video pourAbonnes;
    private Video privee;

    @BeforeEach
    void setUp() {
        auteur = TestUsers.active(users);
        publique = video(VideoVisibility.PUBLIC, VideoStatus.PUBLISHED);
        pourAbonnes = video(VideoVisibility.FOLLOWERS, VideoStatus.PUBLISHED);
        privee = video(VideoVisibility.PRIVATE, VideoStatus.PUBLISHED);
    }

    @Test
    @DisplayName("Un visiteur anonyme ne voit que les vidéos publiques")
    void anonyme() {
        assertThat(vuesPar(null)).containsExactly(publique.getId());
    }

    @Test
    @DisplayName("Un visiteur connecté mais non abonné ne voit que les vidéos publiques")
    void connecteMaisPasAbonne() {
        User passant = TestUsers.active(users);
        assertThat(vuesPar(passant.getId())).containsExactly(publique.getId());
    }

    @Test
    @DisplayName("Un abonné voit aussi les vidéos réservées aux abonnés")
    void abonne() {
        User suiveur = TestUsers.active(users);
        utilisateurs.follow(suiveur.getId(), auteur.getId());

        assertThat(vuesPar(suiveur.getId()))
                .containsExactlyInAnyOrder(publique.getId(), pourAbonnes.getId())
                .doesNotContain(privee.getId());
    }

    @Test
    @DisplayName("Le propriétaire voit tout, y compris ses vidéos privées")
    void proprietaire() {
        assertThat(vuesPar(auteur.getId()))
                .containsExactlyInAnyOrder(
                        publique.getId(), pourAbonnes.getId(), privee.getId());
    }

    @Test
    @DisplayName("Le propriétaire voit sa vidéo en cours de traitement")
    void enCoursDeTraitement() {
        // Pendant les minutes que dure le transcodage, il doit pouvoir constater que sa
        // publication a bien été prise en compte.
        Video enPreparation = video(VideoVisibility.PUBLIC, VideoStatus.PROCESSING);

        assertThat(vuesPar(auteur.getId())).contains(enPreparation.getId());
        assertThat(vuesPar(null)).doesNotContain(enPreparation.getId());
    }

    @Test
    @DisplayName("Une vidéo retirée ou masquée par la modération ne réapparaît pour personne")
    void retiree() {
        // Une décision de modération ne se contourne pas en regardant son propre profil. La
        // modération masque avec REJECTED mais sans motif : c'est ce qui la distingue d'un
        // refus technique, que l'auteur, lui, doit voir.
        Video retiree = video(VideoVisibility.PUBLIC, VideoStatus.REMOVED);
        Video refusee = video(VideoVisibility.PUBLIC, VideoStatus.REJECTED);

        assertThat(vuesPar(auteur.getId()))
                .doesNotContain(retiree.getId(), refusee.getId());
    }

    @Test
    @DisplayName("L'auteur voit ses vidéos refusées par le traitement, et lui seul")
    void refusTechnique() {
        // Sans cela, une vidéo trop longue disparaissait sans un mot : son auteur ne pouvait
        // pas savoir qu'il fallait la raccourcir.
        Video tropLongue = video(VideoVisibility.PUBLIC, VideoStatus.REJECTED);
        tropLongue.setRejectionReason(VideoRejectionReason.TOO_LONG);
        videos.save(tropLongue);

        assertThat(vuesPar(auteur.getId())).contains(tropLongue.getId());
        assertThat(vuesPar(null)).doesNotContain(tropLongue.getId());
        assertThat(vuesPar(TestUsers.active(users).getId())).doesNotContain(tropLongue.getId());
    }

    @Test
    @DisplayName("Un blocage ferme le profil dans les deux sens")
    void blocage() {
        User bloque = TestUsers.active(users);
        User bloqueur = TestUsers.active(users);

        // L'auteur bloque quelqu'un : ce quelqu'un ne voit plus rien.
        utilisateurs.block(auteur.getId(), bloque.getId());
        assertThat(vuesPar(bloque.getId())).isEmpty();

        // Et dans l'autre sens : celui qui a bloqué l'auteur ne voit rien non plus.
        utilisateurs.block(bloqueur.getId(), auteur.getId());
        assertThat(vuesPar(bloqueur.getId())).isEmpty();
    }

    // ------------------------------------------------------------------

    private List<UUID> vuesPar(UUID visiteur) {
        return profils.duProfil(auteur.getId(), visiteur, null, null, 20)
                .items().stream().map(Video::getId).toList();
    }

    private Video video(VideoVisibility visibilite, VideoStatus statut) {
        Video v = new Video();
        v.setAuthor(auteur);
        v.setOriginalKey("uploads/" + auteur.getId() + "/video/" + UUID.randomUUID());
        v.setStatus(statut);
        v.setVisibility(visibilite);
        return videos.save(v);
    }
}
