package com.rakire.graphql;

import com.rakire.domain.messaging.Message;
import com.rakire.storage.ObjectStorage;
import com.rakire.storage.StorageProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * L'URL d'une pièce jointe de message.
 *
 * <p>Sans base ni stockage réel : ce qui compte ici est <strong>quel bucket</strong> est
 * interrogé et avec quelle durée, pas le contenu de la signature.
 */
class MessageMediaUrlTest {

    private static final Duration LECTURE = Duration.ofHours(2);

    @Test
    @DisplayName("Le média est signé sur le bucket privé, jamais servi par le CDN public")
    void signeSurLeBucketPrive() {
        // Une pièce jointe envoyée en privé ne doit pas dépendre d'un secret d'URL
        // publique : c'est tout l'objet de R32.
        ObjectStorage storage = mock(ObjectStorage.class);
        when(storage.presignGet(any(), any(), any()))
                .thenReturn(URI.create("https://stockage.test/signe?X-Amz-Signature=abc"));
        MessagingFieldsController controleur = new MessagingFieldsController(storage, proprietes());

        String cle = "uploads/11111111-1111-1111-1111-111111111111/message_media/photo.jpg";
        String url = controleur.mediaUrl(message(cle));

        verify(storage).presignGet(eq("rakire-uploads"), eq(cle), eq(LECTURE));
        assertThat(url).contains("X-Amz-Signature");
    }

    @Test
    @DisplayName("Un message sans pièce jointe n'interroge pas le stockage")
    void sansMediaAucunAppel() {
        ObjectStorage storage = mock(ObjectStorage.class);
        MessagingFieldsController controleur = new MessagingFieldsController(storage, proprietes());

        assertThat(controleur.mediaUrl(message(null))).isNull();
        verifyNoInteractions(storage);
    }

    private static Message message(String mediaKey) {
        Message message = new Message();
        message.setMediaKey(mediaKey);
        return message;
    }

    private static StorageProperties proprietes() {
        return new StorageProperties("http://stockage.test", "auto", "cle", "secret", true,
                "rakire-uploads", "rakire-media", "rakire-media-private",
                Duration.ofMinutes(15), LECTURE, Duration.ofDays(7), usages());
    }

    /** Toutes les règles d'usage sont obligatoires : le démarrage échoue si l'une manque. */
    private static Map<com.rakire.storage.UploadUsage, StorageProperties.UsageRules> usages() {
        StorageProperties.UsageRules regles = new StorageProperties.UsageRules(
                org.springframework.util.unit.DataSize.ofMegabytes(25), List.of("image/jpeg"));
        return Map.of(
                com.rakire.storage.UploadUsage.VIDEO, regles,
                com.rakire.storage.UploadUsage.AVATAR, regles,
                com.rakire.storage.UploadUsage.MESSAGE_MEDIA, regles,
                com.rakire.storage.UploadUsage.EVENT_COVER, regles);
    }
}
