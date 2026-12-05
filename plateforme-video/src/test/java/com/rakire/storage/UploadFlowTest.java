package com.rakire.storage;

import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.ratelimit.InMemoryRateLimiter;
import com.rakire.ratelimit.RateLimitProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Parcours complet d'un envoi contre un vrai stockage S3.
 *
 * <p>SeaweedFS plutôt qu'une doublure : les signatures, les en-têtes signés et les codes
 * d'erreur sont précisément ce qu'on veut vérifier, et c'est aussi l'émulateur utilisé en
 * développement — tester contre autre chose validerait autre chose.
 */
@Testcontainers
class UploadFlowTest {

    private static final String ACCESS_KEY = "rakire-local";
    private static final String SECRET_KEY = "rakire-local-secret";
    private static final String UPLOADS = "rakire-uploads";
    private static final String MEDIA = "rakire-media";
    private static final String MEDIA_PRIVE = "rakire-media-private";

    @Container
    static final GenericContainer<?> SEAWEEDFS =
            new GenericContainer<>(DockerImageName.parse("chrislusf/seaweedfs:3.97"))
                    .withCopyFileToContainer(
                            MountableFile.forClasspathResource("seaweedfs-s3.json"),
                            "/etc/seaweedfs/s3.json")
                    .withCommand("server -dir=/data -s3 -s3.port=8333 -s3.config=/etc/seaweedfs/s3.json")
                    .withExposedPorts(8333)
                    .waitingFor(Wait.forListeningPort().withStartupTimeout(Duration.ofMinutes(2)));

    private static StorageProperties properties;
    private static S3ObjectStorage storage;
    private static UploadService uploads;

    private static final UUID MOI = UUID.randomUUID();
    private static final UUID AUTRE = UUID.randomUUID();

    @BeforeAll
    static void demarrer() {
        String endpoint = "http://" + SEAWEEDFS.getHost() + ":" + SEAWEEDFS.getMappedPort(8333);

        properties = new StorageProperties(endpoint, "auto", ACCESS_KEY, SECRET_KEY, true,
                UPLOADS, MEDIA, MEDIA_PRIVE, Duration.ofMinutes(15), Duration.ofHours(2),
                Duration.ofDays(7),
                Map.of(
                        UploadUsage.VIDEO, new StorageProperties.UsageRules(
                                DataSize.ofMegabytes(25), List.of("video/mp4")),
                        UploadUsage.AVATAR, new StorageProperties.UsageRules(
                                DataSize.ofMegabytes(5), List.of("image/jpeg")),
                        UploadUsage.MESSAGE_MEDIA, new StorageProperties.UsageRules(
                                DataSize.ofMegabytes(10), List.of("image/jpeg")),
                        UploadUsage.EVENT_COVER, new StorageProperties.UsageRules(
                                DataSize.ofMegabytes(5), List.of("image/jpeg"))));

        creerLesBuckets(endpoint);

        storage = new S3ObjectStorage(properties);
        uploads = new UploadService(storage, properties, new SizeOnlyMediaValidator(properties),
                new InMemoryRateLimiter(limites(), Clock.systemUTC()), limites());
    }

    @Test
    @DisplayName("Une URL présignée accepte l'envoi, et l'objet est bien stocké")
    void envoiComplet() throws Exception {
        byte[] contenu = "ceci n'est pas vraiment une video".getBytes(StandardCharsets.UTF_8);

        ObjectStorage.PresignedUpload ticket =
                uploads.authorize(MOI, UploadUsage.VIDEO, "video/mp4", contenu.length);

        assertThat(envoyer(ticket, contenu, "video/mp4")).isEqualTo(200);

        ObjectStorage.ObjectInfo info = uploads.verifyOwnedObject(MOI, UploadUsage.VIDEO, ticket.key());
        assertThat(info.sizeBytes()).isEqualTo(contenu.length);
    }

    @Test
    @DisplayName("Un envoi d'une taille différente de celle annoncée est refusé par le stockage")
    void tailleImposeeParLaSignature() throws Exception {
        // C'est le point qui rend la limite de taille efficace : le refus intervient au
        // niveau du stockage, sans que le serveur ait à inspecter quoi que ce soit.
        ObjectStorage.PresignedUpload ticket =
                uploads.authorize(MOI, UploadUsage.VIDEO, "video/mp4", 10);

        byte[] trop = new byte[5000];

        assertThat(envoyer(ticket, trop, "video/mp4"))
                .as("Content-Length est signé : une autre taille invalide la signature")
                .isNotEqualTo(200);
        assertThat(storage.head(UPLOADS, ticket.key())).isEmpty();
    }

    @Test
    @DisplayName("Un type hors liste blanche est refusé avant même de signer")
    void typeRefuse() {
        assertThatThrownBy(() -> uploads.authorize(MOI, UploadUsage.VIDEO, "application/x-msdownload", 100))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.UPLOAD_TYPE_NOT_ALLOWED);
    }

    @Test
    @DisplayName("Une taille annoncée au-delà de la limite est refusée avant même de signer")
    void tailleRefusee() {
        assertThatThrownBy(() -> uploads.authorize(MOI, UploadUsage.AVATAR, "image/jpeg",
                DataSize.ofMegabytes(6).toBytes()))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.UPLOAD_TOO_LARGE);
    }

    @Test
    @DisplayName("On ne peut pas référencer le fichier de quelqu'un d'autre")
    void cleDUnAutreUtilisateur() throws Exception {
        byte[] contenu = "fichier de l'autre".getBytes(StandardCharsets.UTF_8);
        ObjectStorage.PresignedUpload ticket =
                uploads.authorize(AUTRE, UploadUsage.VIDEO, "video/mp4", contenu.length);
        assertThat(envoyer(ticket, contenu, "video/mp4")).isEqualTo(200);

        // L'objet existe bel et bien : seul son propriétaire change.
        assertThat(storage.head(UPLOADS, ticket.key())).isPresent();

        assertThatThrownBy(() -> uploads.verifyOwnedObject(MOI, UploadUsage.VIDEO, ticket.key()))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.OBJECT_NOT_FOUND);
    }

    @Test
    @DisplayName("Une clé jamais envoyée est refusée")
    void objetInexistant() {
        String cle = ObjectKeys.nouvelle(MOI, UploadUsage.VIDEO);

        assertThatThrownBy(() -> uploads.verifyOwnedObject(MOI, UploadUsage.VIDEO, cle))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.OBJECT_NOT_FOUND);
    }

    @Test
    @DisplayName("Le ménage supprime les fichiers bruts devenus trop vieux")
    void menageDesFichiersBruts() throws Exception {
        byte[] contenu = "brut abandonne".getBytes(StandardCharsets.UTF_8);
        ObjectStorage.PresignedUpload ticket =
                uploads.authorize(MOI, UploadUsage.AVATAR, "image/jpeg", contenu.length);
        assertThat(envoyer(ticket, contenu, "image/jpeg")).isEqualTo(200);

        // Plutôt que d'attendre sept jours, on avance l'horloge du job.
        Clock plusTard = Clock.fixed(Instant.now().plus(Duration.ofDays(8)), ZoneOffset.UTC);
        int supprimes = new RawUploadCleanupJob(storage, properties, plusTard).purgerMaintenant();

        assertThat(supprimes).isPositive();
        assertThat(storage.head(UPLOADS, ticket.key())).isEmpty();
    }

    // ------------------------------------------------------------------

    private static int envoyer(ObjectStorage.PresignedUpload ticket, byte[] contenu, String contentType)
            throws Exception {
        HttpResponse<String> reponse = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(ticket.url())
                        .header("Content-Type", contentType)
                        .PUT(HttpRequest.BodyPublishers.ofByteArray(contenu))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        return reponse.statusCode();
    }

    private static void creerLesBuckets(String endpoint) {
        try (S3Client client = S3Client.builder()
                .endpointOverride(URI.create(endpoint))
                .region(Region.of("auto"))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(ACCESS_KEY, SECRET_KEY)))
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
                .build()) {
            client.createBucket(CreateBucketRequest.builder().bucket(UPLOADS).build());
            client.createBucket(CreateBucketRequest.builder().bucket(MEDIA).build());
            client.createBucket(CreateBucketRequest.builder().bucket(MEDIA_PRIVE).build());
        }
    }

    private static RateLimitProperties limites() {
        RateLimitProperties.Quota large = new RateLimitProperties.Quota(1000, Duration.ofHours(1));
        return new RateLimitProperties(true, List.of(), 1000, large, large, large, large, large,
                new RateLimitProperties.SmsBudget(500, Duration.ofHours(1), 0.8));
    }
}
