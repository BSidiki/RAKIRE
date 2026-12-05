package com.rakire.storage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.services.s3.S3Configuration;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.model.CopyObjectRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Stockage S3, indifféremment émulateur local ou Cloudflare R2.
 *
 * <p>R2 attend la région {@code auto} ; l'émulateur accepte n'importe laquelle. Le style de
 * chemin ({@code /bucket/cle}) est requis en local, puisqu'il n'existe pas de nom de domaine
 * par bucket.
 */
@Component
public class S3ObjectStorage implements ObjectStorage {

    private static final Logger log = LoggerFactory.getLogger(S3ObjectStorage.class);

    private final S3Client client;
    private final S3Presigner presigner;

    public S3ObjectStorage(StorageProperties properties) {
        StaticCredentialsProvider credentials = StaticCredentialsProvider.create(
                AwsBasicCredentials.create(properties.accessKey(), properties.secretKey()));
        Region region = Region.of(properties.region());
        URI endpoint = URI.create(properties.endpoint());
        // Envoi en un seul bloc, jamais en flux découpé signé (aws-chunked).
        //
        // Depuis sa version 2.30, le SDK découpe les envois et y ajoute d'office des sommes de
        // contrôle. AWS sait décoder ce format ; les stockages compatibles S3 ne le savent pas
        // tous. SeaweedFS le conservait tel quel : chaque playlist commençait par
        // « e9;chunk-signature=... », chaque segment et chaque miniature aussi, et plus aucune
        // vidéo n'était lisible. Cloudflare R2 demande le même réglage pour les SDK récents :
        // ce n'est donc pas une concession au développement, c'est la configuration juste
        // partout.
        S3Configuration configuration = S3Configuration.builder()
                .pathStyleAccessEnabled(properties.pathStyle())
                .chunkedEncodingEnabled(false)
                .build();

        this.client = S3Client.builder()
                .endpointOverride(endpoint)
                .region(region)
                .credentialsProvider(credentials)
                .serviceConfiguration(configuration)
                .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED)
                .build();

        this.presigner = S3Presigner.builder()
                .endpointOverride(endpoint)
                .region(region)
                .credentialsProvider(credentials)
                .serviceConfiguration(configuration)
                .build();

        log.info("Stockage objet : {} (region {}, chemins {})", properties.endpoint(),
                properties.region(), properties.pathStyle() ? "par bucket dans l'URL" : "par sous-domaine");
    }

    /**
     * {@code contentLength} est posé sur la requête signée : il entre dans la signature, donc
     * un client qui enverrait une taille différente verrait son envoi refusé par le stockage
     * lui-même, avant tout transfert complet.
     */
    @Override
    public PresignedUpload presignPut(String bucket, String key, String contentType,
                                      long contentLength, Duration ttl) {
        PutObjectRequest objet = PutObjectRequest.builder()
                .bucket(bucket)
                .key(key)
                .contentType(contentType)
                .contentLength(contentLength)
                .build();

        PresignedPutObjectRequest signee = presigner.presignPutObject(PutObjectPresignRequest.builder()
                .signatureDuration(ttl)
                .putObjectRequest(objet)
                .build());

        return new PresignedUpload(URI.create(signee.url().toString()),
                key, signee.expiration(), contentLength);
    }

    @Override
    public URI presignGet(String bucket, String key, Duration ttl) {
        return URI.create(presigner.presignGetObject(GetObjectPresignRequest.builder()
                .signatureDuration(ttl)
                .getObjectRequest(GetObjectRequest.builder().bucket(bucket).key(key).build())
                .build()).url().toString());
    }

    @Override
    public void copy(String sourceBucket, String sourceKey, String targetBucket, String targetKey) {
        client.copyObject(CopyObjectRequest.builder()
                .sourceBucket(sourceBucket).sourceKey(sourceKey)
                .destinationBucket(targetBucket).destinationKey(targetKey)
                .build());
    }

    /**
     * Requête HTTP Range : le stockage n'envoie que la tranche demandée.
     *
     * <p>Un objet plus court que la tranche est rendu en entier, sans erreur — c'est le
     * comportement de S3, et il convient : un fichier trop court pour porter une signature
     * sera de toute façon rejeté par la validation.
     */
    @Override
    public byte[] readPrefix(String bucket, String key, int nbOctets) {
        try {
            return client.getObjectAsBytes(GetObjectRequest.builder()
                    .bucket(bucket).key(key)
                    .range("bytes=0-" + (nbOctets - 1))
                    .build()).asByteArray();
        } catch (NoSuchKeyException e) {
            throw new ApiException(ErrorCode.OBJECT_NOT_FOUND, "Fichier introuvable");
        }
    }

    @Override
    public void put(String bucket, String key, byte[] contenu, String contentType) {
        client.putObject(PutObjectRequest.builder()
                        .bucket(bucket).key(key).contentType(contentType)
                        .contentLength((long) contenu.length)
                        .build(),
                RequestBody.fromBytes(contenu));
    }

    @Override
    public Optional<ObjectInfo> head(String bucket, String key) {
        try {
            HeadObjectResponse reponse = client.headObject(HeadObjectRequest.builder()
                    .bucket(bucket).key(key).build());
            return Optional.of(new ObjectInfo(key, reponse.contentLength(),
                    reponse.contentType(), reponse.lastModified()));
        } catch (NoSuchKeyException e) {
            return Optional.empty();
        } catch (S3Exception e) {
            // 404 sans corps : certains fournisseurs répondent ainsi à un HEAD sur clé absente.
            if (e.statusCode() == 404) {
                return Optional.empty();
            }
            throw e;
        }
    }

    @Override
    public void delete(String bucket, String key) {
        client.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(key).build());
    }

    @Override
    public List<ObjectInfo> listOlderThan(String bucket, String prefix, Instant avant) {
        List<ObjectInfo> anciens = new ArrayList<>();
        client.listObjectsV2Paginator(ListObjectsV2Request.builder()
                        .bucket(bucket).prefix(prefix).build())
                .contents()
                .forEach(objet -> {
                    if (objet.lastModified().isBefore(avant)) {
                        anciens.add(new ObjectInfo(objet.key(), objet.size(), null, objet.lastModified()));
                    }
                });
        return anciens;
    }
}
