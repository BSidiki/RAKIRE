package com.rakire.storage;

import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

/**
 * Ce qui franchit — ou non — la frontière entre le bucket privé et le bucket public.
 *
 * <p>C'est le seul chemin par lequel un fichier envoyé par un client devient visible de
 * tous. Une erreur ici publierait ce qu'un client modifié a bien voulu déposer.
 *
 * <p>Stockage en mémoire plutôt que conteneur : ce qui est vérifié est une règle de
 * décision, pas le comportement de S3.
 */
class PublishValidationTest {

    /** Un stockage objet en mémoire, qui note ce qu'on lui demande. */
    private static class StockageEnMemoire implements ObjectStorage {
        final Map<String, byte[]> objets = new HashMap<>();
        final List<String> copiesVersLePublic = new ArrayList<>();

        void deposer(String bucket, String cle, byte[] contenu) {
            objets.put(bucket + '/' + cle, contenu);
        }

        @Override public PresignedUpload presignPut(String b, String k, String t, long s, Duration d) {
            throw new UnsupportedOperationException();
        }
        @Override public URI presignGet(String b, String k, Duration d) {
            throw new UnsupportedOperationException();
        }
        @Override public void copy(String bs, String ks, String bc, String kc) {
            byte[] contenu = objets.get(bs + '/' + ks);
            objets.put(bc + '/' + kc, contenu);
            copiesVersLePublic.add(kc);
        }
        @Override public void put(String b, String k, byte[] c, String t) {
            objets.put(b + '/' + k, c);
        }
        @Override public Optional<ObjectInfo> head(String b, String k) {
            byte[] contenu = objets.get(b + '/' + k);
            return contenu == null
                    ? Optional.empty()
                    : Optional.of(new ObjectInfo(k, contenu.length, null, Instant.now()));
        }
        @Override public void delete(String b, String k) {
            objets.remove(b + '/' + k);
        }
        @Override public List<ObjectInfo> listOlderThan(String b, String p, Instant a) {
            return List.of();
        }
        @Override public byte[] readPrefix(String b, String k, int n) {
            byte[] contenu = objets.get(b + '/' + k);
            if (contenu == null) {
                throw new ApiException(ErrorCode.OBJECT_NOT_FOUND, "Fichier introuvable");
            }
            return contenu.length <= n ? contenu : java.util.Arrays.copyOfRange(contenu, 0, n);
        }
    }

    private StockageEnMemoire stockage;
    private SignatureMediaValidator validateur;
    private StorageProperties proprietes;
    private UUID moi;
    private String cleBrute;

    @BeforeEach
    void setUp() {
        stockage = new StockageEnMemoire();
        proprietes = TestStorageProperties.parDefaut();
        validateur = new SignatureMediaValidator(proprietes, stockage);
        moi = UUID.randomUUID();
        cleBrute = ObjectKeys.nouvelle(moi, UploadUsage.AVATAR);
    }

    @Test
    @DisplayName("Une vraie image est acceptée")
    void imageValide() {
        stockage.deposer(proprietes.uploadsBucket(), cleBrute, jpeg());

        assertThat(stockage.head(proprietes.uploadsBucket(), cleBrute)).isPresent();
        validateur.validate(
                stockage.head(proprietes.uploadsBucket(), cleBrute).get(), UploadUsage.AVATAR);
    }

    @Test
    @DisplayName("Un exécutable déposé à la place d'une image est refusé")
    void executableRefuse() {
        // Le client avait annoncé image/jpeg en demandant le lien : seul le contenu le
        // contredit.
        stockage.deposer(proprietes.uploadsBucket(), cleBrute,
                new byte[] {'M', 'Z', (byte) 0x90, 0, 3, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0});

        ApiException erreur = catchThrowableOfType(
                () -> validateur.validate(
                        stockage.head(proprietes.uploadsBucket(), cleBrute).get(),
                        UploadUsage.AVATAR),
                ApiException.class);

        assertThat(erreur).isNotNull();
        assertThat(stockage.copiesVersLePublic)
                .as("rien ne doit atteindre le bucket public")
                .isEmpty();
    }

    @Test
    @DisplayName("Une vidéo déposée à la place d'un avatar est refusée")
    void mauvaisUsage() {
        // Le format est reconnu et parfaitement valide — il n'est simplement pas accepté
        // pour cet usage. C'est le type réel qui décide, jamais celui annoncé.
        byte[] mp4 = new byte[16];
        System.arraycopy("ftyp".getBytes(StandardCharsets.US_ASCII), 0, mp4, 4, 4);
        System.arraycopy("isom".getBytes(StandardCharsets.US_ASCII), 0, mp4, 8, 4);
        stockage.deposer(proprietes.uploadsBucket(), cleBrute, mp4);

        assertThatThrownBy(() -> validateur.validate(
                stockage.head(proprietes.uploadsBucket(), cleBrute).get(), UploadUsage.AVATAR))
                .isInstanceOf(ApiException.class);
    }

    @Test
    @DisplayName("Un fichier vide est refusé")
    void fichierVide() {
        stockage.deposer(proprietes.uploadsBucket(), cleBrute, new byte[0]);

        assertThatThrownBy(() -> validateur.validate(
                stockage.head(proprietes.uploadsBucket(), cleBrute).get(), UploadUsage.AVATAR))
                .isInstanceOf(ApiException.class);
    }

    @Test
    @DisplayName("La clé publiée ne ressemble jamais à celle du brut")
    void clePublieeDistincte() {
        String publiee = ObjectKeys.publiee(moi, UploadUsage.AVATAR);

        // Deux préfixes distincts : une clé lue quelque part dit d'elle-même si elle
        // désigne un brut jamais vérifié ou un fichier validé.
        assertThat(cleBrute).startsWith("uploads/");
        assertThat(publiee).doesNotStartWith("uploads/").startsWith("avatars/");
        assertThat(publiee).contains(moi.toString());
    }

    private static byte[] jpeg() {
        byte[] donnees = new byte[16];
        donnees[0] = (byte) 0xFF;
        donnees[1] = (byte) 0xD8;
        donnees[2] = (byte) 0xFF;
        donnees[3] = (byte) 0xE0;
        return donnees;
    }
}
