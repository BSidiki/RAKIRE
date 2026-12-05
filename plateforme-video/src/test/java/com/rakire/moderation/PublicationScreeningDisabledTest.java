package com.rakire.moderation;

import com.rakire.support.PostgresTestcontainer;
import com.rakire.support.TestSecrets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * Par défaut, rien ne part chez le fournisseur à la publication : envoyer tous les contenus
 * publics hors du Burkina attend l'avis de la CIL (R16, R42).
 */
@SpringBootTest
@Import(PostgresTestcontainer.class)
class PublicationScreeningDisabledTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @MockitoBean
    ContentModerator analyseur;

    @Autowired
    ModerationScreeningSteps etapes;

    @Test
    @DisplayName("Désactivée par défaut : aucun contenu n'est transmis")
    void desactiveeParDefaut() {
        assertThat(etapes.analyserLesPublications()).isZero();
        verifyNoInteractions(analyseur);
    }
}
