package com.rakire.storage;

import org.springframework.util.unit.DataSize;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Configuration de stockage pour les tests qui ne démarrent pas Spring.
 *
 * <p>Les valeurs reprennent celles d'{@code application.yml} : un test qui passerait avec
 * des règles plus permissives que la production ne prouverait rien.
 */
final class TestStorageProperties {

    private TestStorageProperties() {
    }

    static StorageProperties parDefaut() {
        return pour("http://localhost:8333", "cle", "secret");
    }

    /** Mêmes règles, vers un stockage réel (conteneur de test). */
    static StorageProperties pour(String endpoint, String accessKey, String secretKey) {
        return new StorageProperties(
                endpoint,
                "auto",
                accessKey,
                secretKey,
                true,
                "rakire-uploads",
                "rakire-media",
                "rakire-media-private",
                Duration.ofMinutes(15),
                Duration.ofHours(2),
                Duration.ofDays(7),
                Map.of(
                        UploadUsage.VIDEO, new StorageProperties.UsageRules(
                                DataSize.ofMegabytes(25),
                                List.of("video/mp4", "video/quicktime")),
                        UploadUsage.AVATAR, new StorageProperties.UsageRules(
                                DataSize.ofMegabytes(5),
                                List.of("image/jpeg", "image/png", "image/webp")),
                        UploadUsage.EVENT_COVER, new StorageProperties.UsageRules(
                                DataSize.ofMegabytes(5),
                                List.of("image/jpeg", "image/png", "image/webp")),
                        UploadUsage.MESSAGE_MEDIA, new StorageProperties.UsageRules(
                                DataSize.ofMegabytes(10),
                                List.of("image/jpeg", "image/png", "image/webp",
                                        "audio/mpeg", "audio/mp4", "audio/ogg"))));
    }
}
