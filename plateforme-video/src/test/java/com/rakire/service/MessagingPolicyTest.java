package com.rakire.service;

import com.rakire.domain.enums.DmPolicy;
import com.rakire.domain.user.User;
import com.rakire.security.AuthProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Matrice complète de « qui peut écrire à qui ».
 *
 * <p>Sans base ni contexte Spring : la règle est purement décisionnelle, et c'est elle qui
 * protège les mineurs. Elle mérite d'être vérifiée exhaustivement et instantanément.
 */
class MessagingPolicyTest {

    private static final Clock HORLOGE = Clock.fixed(Instant.parse("2026-09-23T12:00:00Z"), ZoneOffset.UTC);

    private final MessagingPolicy policy = new MessagingPolicy(proprietes(16), HORLOGE);

    private static final UserRelations INCONNUS = new UserRelations(false, false, false);
    private static final UserRelations JE_LE_SUIS = new UserRelations(true, false, false);
    private static final UserRelations IL_ME_SUIT = new UserRelations(false, true, false);
    private static final UserRelations MUTUELS = new UserRelations(true, true, false);
    private static final UserRelations BLOQUES = new UserRelations(true, true, true);

    @Nested
    @DisplayName("Entre adultes")
    class EntreAdultes {

        private final User moi = adulte(DmPolicy.MUTUAL);

        @Test
        @DisplayName("MUTUAL exige un abonnement réciproque")
        void mutuel() {
            assertThat(policy.canMessage(moi, adulte(DmPolicy.MUTUAL), MUTUELS)).isTrue();
            assertThat(policy.canMessage(moi, adulte(DmPolicy.MUTUAL), JE_LE_SUIS)).isFalse();
            assertThat(policy.canMessage(moi, adulte(DmPolicy.MUTUAL), IL_ME_SUIT)).isFalse();
            assertThat(policy.canMessage(moi, adulte(DmPolicy.MUTUAL), INCONNUS)).isFalse();
        }

        @Test
        @DisplayName("FOLLOWERS accepte ses abonnés")
        void abonnes() {
            // Le destinataire accepte ceux qui le suivent : c'est moi qui dois le suivre.
            assertThat(policy.canMessage(moi, adulte(DmPolicy.FOLLOWERS), JE_LE_SUIS)).isTrue();
            assertThat(policy.canMessage(moi, adulte(DmPolicy.FOLLOWERS), MUTUELS)).isTrue();
            assertThat(policy.canMessage(moi, adulte(DmPolicy.FOLLOWERS), IL_ME_SUIT)).isFalse();
            assertThat(policy.canMessage(moi, adulte(DmPolicy.FOLLOWERS), INCONNUS)).isFalse();
        }

        @Test
        @DisplayName("NOBODY n'accepte personne")
        void personne() {
            assertThat(policy.canMessage(moi, adulte(DmPolicy.NOBODY), MUTUELS)).isFalse();
        }
    }

    @Nested
    @DisplayName("Protection des mineurs")
    class Mineurs {

        @Test
        @DisplayName("Un mineur n'échange qu'avec ses abonnements mutuels")
        void mineurLimiteAuxMutuels() {
            User mineur = age(14, DmPolicy.FOLLOWERS);

            // FOLLOWERS autoriserait un simple abonné : la protection des mineurs prime.
            assertThat(policy.canMessage(adulte(DmPolicy.MUTUAL), mineur, JE_LE_SUIS)).isFalse();
            assertThat(policy.canMessage(adulte(DmPolicy.MUTUAL), mineur, MUTUELS)).isTrue();
        }

        @Test
        @DisplayName("La règle s'applique aussi quand c'est l'expéditeur qui est mineur")
        void mineurExpediteur() {
            // Protéger le seul destinataire ne suffirait pas : un adulte pourrait être
            // sollicité par un mineur sans lien réciproque.
            User mineur = age(14, DmPolicy.MUTUAL);

            assertThat(policy.canMessage(mineur, adulte(DmPolicy.FOLLOWERS), JE_LE_SUIS)).isFalse();
            assertThat(policy.canMessage(mineur, adulte(DmPolicy.FOLLOWERS), MUTUELS)).isTrue();
        }

        @Test
        @DisplayName("À l'âge pivot exactement, la restriction ne s'applique plus")
        void ageDeBascule() {
            assertThat(policy.canMessage(adulte(DmPolicy.MUTUAL), age(16, DmPolicy.FOLLOWERS), JE_LE_SUIS))
                    .as("16 ans révolus : la règle des mineurs ne joue plus")
                    .isTrue();
            assertThat(policy.canMessage(adulte(DmPolicy.MUTUAL), age(15, DmPolicy.FOLLOWERS), JE_LE_SUIS))
                    .isFalse();
        }
    }

    @Test
    @DisplayName("Un blocage ferme l'échange avant toute autre règle")
    void blocagePrimeSurTout() {
        // Mutuels et politique permissive : seul le blocage explique le refus.
        assertThat(policy.canMessage(adulte(DmPolicy.FOLLOWERS), adulte(DmPolicy.FOLLOWERS), BLOQUES)).isFalse();
    }

    @Test
    @DisplayName("Un visiteur anonyme ne peut écrire à personne")
    void anonyme() {
        assertThat(policy.canMessage(null, adulte(DmPolicy.FOLLOWERS), MUTUELS)).isFalse();
    }

    @Test
    @DisplayName("On ne s'écrit pas à soi-même")
    void soiMeme() {
        User moi = adulte(DmPolicy.FOLLOWERS);
        assertThat(policy.canMessage(moi, moi, MUTUELS)).isFalse();
    }

    // ------------------------------------------------------------------

    private static User adulte(DmPolicy policy) {
        return age(30, policy);
    }

    private static User age(int annees, DmPolicy policy) {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setBirthDate(LocalDate.now(HORLOGE).minusYears(annees));
        user.setDmPolicy(policy);
        return user;
    }

    private static AuthProperties proprietes(int ageMessagerie) {
        return new AuthProperties("plateforme-video", "secret", "pepper",
                Duration.ofMinutes(15), Duration.ofDays(30), Duration.ofMinutes(5),
                5, Duration.ofSeconds(60), 5, 13, ageMessagerie, 18, 18);
    }
}
