package com.rakire.media;

import com.rakire.domain.enums.VideoVisibility;
import com.rakire.storage.ObjectStorage;
import com.rakire.storage.StorageProperties;
import org.springframework.stereotype.Component;

/**
 * Où vit un fichier traité, et comment on y accède.
 *
 * <p>Un bucket est public ou ne l'est pas : une vidéo privée ne peut donc pas cohabiter avec
 * celles que sert le CDN. Selon sa visibilité, une vidéo part dans l'un ou l'autre bucket, et
 * son URL de lecture est soit une URL publique mise en cache par le CDN, soit une URL signée
 * à durée limitée — révocable, contrairement à un lien public partagé une fois pour toutes
 * (R17).
 */
@Component
public class PlaybackUrls {

    private final ObjectStorage storage;
    private final StorageProperties properties;
    private final MediaUrls mediaUrls;

    public PlaybackUrls(ObjectStorage storage, StorageProperties properties, MediaUrls mediaUrls) {
        this.storage = storage;
        this.properties = properties;
        this.mediaUrls = mediaUrls;
    }

    /** Bucket de destination des fichiers traités d'une vidéo de cette visibilité. */
    public String bucketPour(VideoVisibility visibility) {
        return estPublique(visibility) ? properties.mediaBucket() : properties.privateMediaBucket();
    }

    /**
     * URL de lecture.
     *
     * <p><strong>Limite connue</strong> : pour un contenu non public, seule la playlist maître
     * est signée. Les segments qu'elle référence ne le sont pas et seraient refusés. Le
     * transcodage produit donc, pour l'instant, un fichier unique pour ces visibilités — voir
     * R20 dans docs/RISQUES.md.
     */
    public String lecture(VideoVisibility visibility, String key) {
        if (key == null) {
            return null;
        }
        return estPublique(visibility)
                ? mediaUrls.url(key)
                : storage.presignGet(properties.privateMediaBucket(), key,
                        properties.playbackTtl()).toString();
    }

    /**
     * La miniature d'une vidéo non publique est elle aussi protégée : une vignette révèle
     * souvent l'essentiel du contenu.
     */
    public String miniature(VideoVisibility visibility, String key) {
        return lecture(visibility, key);
    }

    private static boolean estPublique(VideoVisibility visibility) {
        return visibility == VideoVisibility.PUBLIC;
    }
}
