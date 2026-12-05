package com.rakire.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Configuration du stockage objet.
 *
 * <p>Passer de l'émulateur local à Cloudflare R2 ne demande qu'un changement de valeurs :
 * point d'accès, région ({@code auto} chez R2), clés, noms de buckets, URL publique. Aucun
 * code ne connaît le fournisseur.
 *
 * @param endpoint       point d'accès S3 (émulateur local, ou {@code https://<compte>.r2.cloudflarestorage.com})
 * @param region         {@code auto} chez R2 ; une région AWS ailleurs
 * @param pathStyle      chemins de la forme {@code /bucket/cle}. Indispensable avec
 *                       l'émulateur, qui n'a pas de DNS par bucket
 * @param uploadsBucket  bucket <strong>privé</strong> des fichiers bruts envoyés par l'app
 * @param mediaBucket    bucket <strong>public</strong> des fichiers traités, servi par le CDN
 * @param privateMediaBucket bucket <strong>privé</strong> des fichiers traités dont l'accès est
 *                       restreint (vidéos privées ou réservées aux abonnés), servi par URL signée
 * @param presignTtl     durée de validité d'une URL d'envoi
 * @param rawRetention   durée au-delà de laquelle un fichier brut jamais utilisé est supprimé
 * @param usages         règles par usage : taille maximale et types acceptés
 */
@ConfigurationProperties(prefix = "app.storage")
public record StorageProperties(
        String endpoint,
        String region,
        String accessKey,
        String secretKey,
        boolean pathStyle,
        String uploadsBucket,
        String mediaBucket,
        String privateMediaBucket,
        Duration presignTtl,
        /** Validité des URL de lecture signées, pour les contenus non publics. */
        Duration playbackTtl,
        Duration rawRetention,
        Map<UploadUsage, UsageRules> usages
) {

    /**
     * Toutes les valeurs sont obligatoires et vérifiées au démarrage. Une règle d'usage
     * absente laisserait passer n'importe quel type ou n'importe quelle taille : mieux vaut
     * refuser de démarrer que protéger à moitié (leçon R1).
     */
    public StorageProperties {
        exiger(endpoint, "app.storage.endpoint");
        exiger(region, "app.storage.region");
        exiger(accessKey, "app.storage.access-key");
        exiger(secretKey, "app.storage.secret-key");
        exiger(uploadsBucket, "app.storage.uploads-bucket");
        exiger(mediaBucket, "app.storage.media-bucket");
        exiger(privateMediaBucket, "app.storage.private-media-bucket");
        exiger(presignTtl, "app.storage.presign-ttl");
        exiger(playbackTtl, "app.storage.playback-ttl");
        exiger(rawRetention, "app.storage.raw-retention");
        exiger(usages, "app.storage.usages");

        for (UploadUsage usage : UploadUsage.values()) {
            if (!usages.containsKey(usage)) {
                throw new IllegalStateException(
                        "app.storage.usages." + usage.name().toLowerCase().replace('_', '-') + " est absent");
            }
        }
        if (uploadsBucket.equals(mediaBucket) || privateMediaBucket.equals(mediaBucket)
                || uploadsBucket.equals(privateMediaBucket)) {
            throw new IllegalStateException(
                    "Les trois buckets doivent être distincts : un fichier brut ne doit jamais être "
                            + "servi au public, et un contenu non public ne doit jamais atterrir dans "
                            + "le bucket ouvert au CDN");
        }
    }

    /**
     * @param maxSize      taille maximale acceptée
     * @param contentTypes liste blanche des types MIME
     */
    public record UsageRules(DataSize maxSize, List<String> contentTypes) {

        public UsageRules {
            if (maxSize == null || maxSize.toBytes() <= 0) {
                throw new IllegalStateException("max-size doit être renseigné et positif");
            }
            if (contentTypes == null || contentTypes.isEmpty()) {
                throw new IllegalStateException(
                        "content-types vide : aucun envoi ne serait possible, et une liste blanche "
                                + "absente vaudrait autorisation générale");
            }
        }

        public boolean accepte(String contentType) {
            return contentType != null && contentTypes.contains(contentType.trim().toLowerCase());
        }
    }

    public UsageRules rules(UploadUsage usage) {
        return usages.get(usage);
    }

    private static void exiger(Object valeur, String propriete) {
        Objects.requireNonNull(valeur, () -> "Propriété manquante : " + propriete);
        if (valeur instanceof String texte && texte.isBlank()) {
            throw new IllegalStateException("Propriété vide : " + propriete);
        }
    }
}
