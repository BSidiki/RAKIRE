package com.rakire.storage;

import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import org.springframework.stereotype.Component;

/**
 * Validation minimale : la taille réellement stockée respecte-t-elle la limite de l'usage.
 *
 * <p>Implémentation provisoire de {@link MediaValidator}, à remplacer quand le worker de
 * transcodage saura sonder le format réel.
 */
@Component
public class SizeOnlyMediaValidator implements MediaValidator {

    private final StorageProperties properties;

    public SizeOnlyMediaValidator(StorageProperties properties) {
        this.properties = properties;
    }

    @Override
    public void validate(ObjectStorage.ObjectInfo info, UploadUsage usage) {
        long max = properties.rules(usage).maxSize().toBytes();
        if (info.sizeBytes() > max) {
            throw new ApiException(ErrorCode.UPLOAD_TOO_LARGE,
                    "Ce fichier dépasse la taille autorisée");
        }
    }
}
