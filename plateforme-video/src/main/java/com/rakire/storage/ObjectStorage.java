package com.rakire.storage;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Stockage objet, vu par le reste de l'application.
 *
 * <p>Une seule implémentation aujourd'hui, fondée sur le protocole S3 : elle sert aussi
 * bien l'émulateur local que Cloudflare R2, la différence tenant entièrement à la
 * configuration. L'interface existe pour que le jour où l'on changerait de protocole —
 * stockage d'un opérateur local, par exemple — le changement reste circonscrit.
 */
public interface ObjectStorage {

    /**
     * URL d'envoi direct, valable {@code ttl}.
     *
     * <p>Le fichier ne transite jamais par le serveur : c'est ce qui permet à l'application
     * mobile d'envoyer vers le stockage sans saturer l'API, et ce que prévoit la règle des
     * fichiers binaires du CLAUDE.md.
     *
     * @param contentLength taille exacte attendue ; signée, donc imposée au client
     */
    PresignedUpload presignPut(String bucket, String key, String contentType,
                               long contentLength, Duration ttl);

    /**
     * URL de lecture signée, valable {@code ttl}.
     *
     * <p>Sert les contenus qui ne peuvent pas vivre dans le bucket public : vidéos privées
     * ou réservées aux abonnés. Contrairement à une URL du CDN, elle cesse d'être valable,
     * ce qui rend révocable un lien partagé.
     */
    URI presignGet(String bucket, String key, Duration ttl);

    /** Recopie un objet d'un bucket vers un autre, sans le faire transiter par l'application. */
    void copy(String sourceBucket, String sourceKey, String targetBucket, String targetKey);

    /** Dépose un contenu produit par le serveur (playlist HLS, miniature, sous-titre). */
    void put(String bucket, String key, byte[] contenu, String contentType);

    /**
     * Lit les premiers octets d'un objet, sans le télécharger en entier.
     *
     * <p>Sert à reconnaître le format réel d'un fichier : quelques dizaines d'octets
     * suffisent pour toutes les signatures qui nous intéressent, et il serait absurde de
     * rapatrier vingt-cinq mégaoctets pour en examiner douze.
     *
     * @return au plus {@code nbOctets}, moins si l'objet est plus court
     */
    byte[] readPrefix(String bucket, String key, int nbOctets);

    /** Métadonnées d'un objet, vide s'il n'existe pas. */
    Optional<ObjectInfo> head(String bucket, String key);

    void delete(String bucket, String key);

    /** Objets d'un bucket dont la dernière modification est antérieure à {@code avant}. */
    List<ObjectInfo> listOlderThan(String bucket, String prefix, Instant avant);

    record PresignedUpload(URI url, String key, Instant expiresAt, long maxSizeBytes) {}

    record ObjectInfo(String key, long sizeBytes, String contentType, Instant lastModified) {}
}
