package com.rakire.storage;

import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/**
 * Vérifie la taille <strong>et le format réel</strong> d'un fichier envoyé.
 *
 * <p>Remplace la validation qui se contentait de la taille. Tant qu'elle était seule, rien
 * ne pouvait être recopié vers le bucket servi au public sans risquer d'y publier ce qu'un
 * client modifié avait bien voulu déposer — un exécutable annoncé {@code image/jpeg}
 * passait tous les contrôles (R18).
 *
 * <p>Ce qui est vérifié ici l'est de la même façon en développement et en production : la
 * différence entre les deux environnements tient au stockage et au service des fichiers,
 * jamais aux règles.
 */
@Component
@Primary
public class SignatureMediaValidator implements MediaValidator {

    private final StorageProperties properties;
    private final ObjectStorage storage;

    public SignatureMediaValidator(StorageProperties properties, ObjectStorage storage) {
        this.properties = properties;
        this.storage = storage;
    }

    @Override
    public void validate(ObjectStorage.ObjectInfo info, UploadUsage usage) {
        StorageProperties.UsageRules regles = properties.rules(usage);

        if (info.sizeBytes() <= 0) {
            throw new ApiException(ErrorCode.INVALID_MEDIA, "Ce fichier est vide");
        }
        if (info.sizeBytes() > regles.maxSize().toBytes()) {
            throw new ApiException(ErrorCode.UPLOAD_TOO_LARGE,
                    "Ce fichier dépasse la taille autorisée");
        }

        byte[] debut = storage.readPrefix(properties.uploadsBucket(), info.key(),
                FileSignatures.OCTETS_NECESSAIRES);
        String reel = FileSignatures.detecter(debut);

        if (reel == null) {
            throw new ApiException(ErrorCode.INVALID_MEDIA,
                    "Ce fichier n'est pas dans un format reconnu");
        }
        // C'est le type réel qui est confronté aux règles de l'usage, jamais celui que le
        // client avait annoncé en demandant le lien.
        if (!regles.accepte(reel)) {
            throw new ApiException(ErrorCode.UPLOAD_TYPE_NOT_ALLOWED,
                    "Ce format de fichier n'est pas accepté");
        }
    }

    /** Le type réel, une fois la validation passée. Sert à publier l'objet correctement. */
    public String typeReel(String objectKey) {
        String reel = FileSignatures.detecter(storage.readPrefix(
                properties.uploadsBucket(), objectKey, FileSignatures.OCTETS_NECESSAIRES));
        if (reel == null) {
            throw new ApiException(ErrorCode.INVALID_MEDIA,
                    "Ce fichier n'est pas dans un format reconnu");
        }
        return reel;
    }
}
