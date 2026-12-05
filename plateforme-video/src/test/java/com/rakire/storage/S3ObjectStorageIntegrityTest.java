package com.rakire.storage;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Ce que le serveur écrit dans le stockage doit en ressortir octet pour octet.
 *
 * <p>Ce test existe parce que ce n'était pas le cas, et qu'aucun autre ne le voyait. Le SDK
 * AWS envoyait les fichiers en flux découpé signé ({@code aws-chunked}) ; SeaweedFS stockait
 * ce flux tel quel, en-têtes de découpage compris. Chaque playlist commençait par
 * {@code e9;chunk-signature=...} au lieu de {@code #EXTM3U}, chaque segment et chaque
 * miniature de même : aucune vidéo transcodée n'était lisible.
 *
 * <p>Contre un vrai SeaweedFS, dans la version et avec la configuration d'identités du
 * {@code docker-compose.yml} : une doublure en mémoire aurait rendu fidèlement les octets
 * et n'aurait rien prouvé.
 */
class S3ObjectStorageIntegrityTest {

    private static final String BUCKET = "rakire-media";

    private static GenericContainer<?> seaweed;
    private static S3ObjectStorage stockage;
    private static String base;

    @BeforeAll
    static void demarrer() {
        seaweed = new GenericContainer<>(DockerImageName.parse("chrislusf/seaweedfs:3.97"))
                .withCommand("server", "-dir=/data", "-s3", "-s3.port=8333",
                        "-s3.config=/etc/seaweedfs/s3.json")
                .withCopyFileToContainer(MountableFile.forHostPath("docker/seaweedfs-s3.json"),
                        "/etc/seaweedfs/s3.json")
                .withExposedPorts(8333)
                .waitingFor(Wait.forHttp("/healthz").forPort(8333).forStatusCode(200)
                        .withStartupTimeout(Duration.ofMinutes(2)));
        seaweed.start();

        base = "http://" + seaweed.getHost() + ":" + seaweed.getMappedPort(8333);

        // Création du bucket par un client distinct : l'adaptateur de l'application ne sait
        // pas créer de bucket, et n'a pas à le savoir.
        try (S3Client admin = S3Client.builder()
                .endpointOverride(URI.create(base))
                .region(Region.of("us-east-1"))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create("rakire-local", "rakire-local-secret")))
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(true).build())
                .build()) {
            admin.createBucket(b -> b.bucket(BUCKET));
        }

        stockage = new S3ObjectStorage(
                TestStorageProperties.pour(base, "rakire-local", "rakire-local-secret"));
    }

    @AfterAll
    static void arreter() {
        if (seaweed != null) {
            seaweed.stop();
        }
    }

    @Test
    @DisplayName("Une playlist écrite par le serveur ressort intacte")
    void playlistIntacte() throws Exception {
        byte[] playlist = """
                #EXTM3U
                #EXT-X-VERSION:3
                #EXTINF:8.333333,
                q240_000.ts
                """.getBytes(StandardCharsets.UTF_8);

        stockage.put(BUCKET, "videos/test/q240.m3u8", playlist, "application/vnd.apple.mpegurl");

        assertThat(lirePubliquement("videos/test/q240.m3u8"))
                .as("le lecteur doit recevoir exactement la playlist, sans en-tête de découpage")
                .isEqualTo(playlist);
    }

    @Test
    @DisplayName("Un segment vidéo volumineux ressort intact")
    void segmentIntact() throws Exception {
        // Plus gros qu'un morceau de découpage (128 Ko) : c'est au-delà que le flux est
        // coupé en plusieurs parties, chacune précédée de sa signature.
        byte[] segment = new byte[300 * 1024];
        Arrays.fill(segment, (byte) 0x47);

        stockage.put(BUCKET, "videos/test/q240_000.ts", segment, "video/mp2t");

        byte[] relu = lirePubliquement("videos/test/q240_000.ts");
        assertThat(relu).hasSize(segment.length);
        assertThat(relu[0]).as("un segment MPEG-TS commence par l'octet de synchronisation 0x47")
                .isEqualTo((byte) 0x47);
        assertThat(relu).isEqualTo(segment);
    }

    /**
     * Lecture par une requête HTTP anonyme, exactement comme le lecteur vidéo du téléphone
     * lit le bucket public — et non par le SDK, qui pourrait masquer le défaut.
     */
    private static byte[] lirePubliquement(String cle) throws Exception {
        HttpResponse<byte[]> reponse = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create(base + "/" + BUCKET + "/" + cle)).GET().build(),
                HttpResponse.BodyHandlers.ofByteArray());
        assertThat(reponse.statusCode()).isEqualTo(200);
        return reponse.body();
    }
}
