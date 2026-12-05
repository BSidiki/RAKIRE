package com.rakire.storage;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * La clé porte l'identifiant de son propriétaire : c'est ce qui permet de refuser, sans
 * accès à la base, qu'un utilisateur référence le fichier d'un autre.
 */
class ObjectKeysTest {

    private static final UUID MOI = UUID.randomUUID();
    private static final UUID AUTRE = UUID.randomUUID();

    @Test
    @DisplayName("La clé générée suit le format attendu et appartient à son auteur")
    void genereUneCleAppartenantALAuteur() {
        String cle = ObjectKeys.nouvelle(MOI, UploadUsage.VIDEO);

        assertThat(cle).startsWith("uploads/" + MOI + "/video/");
        assertThat(ObjectKeys.appartientA(cle, MOI, UploadUsage.VIDEO)).isTrue();
    }

    @Test
    @DisplayName("La clé d'un autre utilisateur est refusée")
    void refuseLaCleDUnAutre() {
        String cleDeLAutre = ObjectKeys.nouvelle(AUTRE, UploadUsage.VIDEO);

        assertThat(ObjectKeys.appartientA(cleDeLAutre, MOI, UploadUsage.VIDEO))
                .as("référencer le fichier d'autrui doit être impossible")
                .isFalse();
    }

    @Test
    @DisplayName("Une clé du bon propriétaire mais du mauvais usage est refusée")
    void refuseLeMauvaisUsage() {
        // Sinon un avatar de 5 Mo pourrait être présenté comme une vidéo, contournant
        // les règles de taille et de format de l'usage visé.
        String avatar = ObjectKeys.nouvelle(MOI, UploadUsage.AVATAR);

        assertThat(ObjectKeys.appartientA(avatar, MOI, UploadUsage.VIDEO)).isFalse();
        assertThat(ObjectKeys.appartientA(avatar, MOI, UploadUsage.AVATAR)).isTrue();
    }

    @Test
    @DisplayName("Les clés fabriquées à la main sont refusées")
    void refuseLesClesForgees() {
        assertThat(ObjectKeys.appartientA("uploads/" + MOI + "/video/../../autre", MOI, UploadUsage.VIDEO))
                .as("remontée de chemin")
                .isFalse();
        assertThat(ObjectKeys.appartientA("rakire-media/quelque-chose", MOI, UploadUsage.VIDEO))
                .as("hors du préfixe uploads/")
                .isFalse();
        assertThat(ObjectKeys.appartientA("uploads/" + MOI + "/video/pas-un-uuid", MOI, UploadUsage.VIDEO))
                .isFalse();
        assertThat(ObjectKeys.appartientA(null, MOI, UploadUsage.VIDEO)).isFalse();
    }

    @Test
    @DisplayName("Deux appels ne produisent jamais la même clé")
    void clesDistinctes() {
        // Une collision écraserait le fichier d'un envoi précédent.
        assertThat(ObjectKeys.nouvelle(MOI, UploadUsage.VIDEO))
                .isNotEqualTo(ObjectKeys.nouvelle(MOI, UploadUsage.VIDEO));
    }
}
