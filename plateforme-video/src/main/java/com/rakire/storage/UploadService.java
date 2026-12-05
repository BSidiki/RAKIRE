package com.rakire.storage;

import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.ratelimit.RateLimitProperties;
import com.rakire.ratelimit.RateLimiter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Délivrance des autorisations d'envoi, et vérification de ce qui a réellement été envoyé.
 *
 * <p>Le fichier ne passe jamais par l'API : l'application obtient ici une URL signée, envoie
 * directement au stockage, puis renvoie la clé dans la mutation de création. Ce service tient
 * les deux bouts — ce qu'on autorise, et ce qu'on accepte de croire ensuite.
 */
@Service
public class UploadService {

    private static final Logger log = LoggerFactory.getLogger(UploadService.class);

    private final ObjectStorage storage;
    private final StorageProperties properties;
    private final MediaValidator validator;
    private final RateLimiter rateLimiter;
    private final RateLimitProperties rateLimits;

    public UploadService(ObjectStorage storage, StorageProperties properties, MediaValidator validator,
                         RateLimiter rateLimiter, RateLimitProperties rateLimits) {
        this.storage = storage;
        this.properties = properties;
        this.validator = validator;
        this.rateLimiter = rateLimiter;
        this.rateLimits = rateLimits;
    }

    /**
     * Autorise un envoi et renvoie l'URL signée.
     *
     * @param sizeBytes taille annoncée ; elle est signée dans l'URL, donc le stockage refusera
     *                  un fichier d'une autre taille
     */
    public ObjectStorage.PresignedUpload authorize(UUID userId, UploadUsage usage,
                                                   String contentType, long sizeBytes) {
        limiterLeDebit(userId);

        StorageProperties.UsageRules regles = properties.rules(usage);
        if (!regles.accepte(contentType)) {
            throw new ApiException(ErrorCode.UPLOAD_TYPE_NOT_ALLOWED,
                    "Ce format de fichier n'est pas accepté");
        }
        if (sizeBytes <= 0 || sizeBytes > regles.maxSize().toBytes()) {
            throw new ApiException(ErrorCode.UPLOAD_TOO_LARGE,
                    "Ce fichier dépasse la taille autorisée");
        }

        String key = ObjectKeys.nouvelle(userId, usage);
        return storage.presignPut(properties.uploadsBucket(), key, contentType,
                sizeBytes, properties.presignTtl());
    }

    /**
     * Vérifie qu'une clé présentée par le client désigne bien un objet existant, lui
     * appartenant, et acceptable.
     *
     * <p>L'appartenance est lue dans la clé, que le serveur a lui-même fabriquée ; la taille
     * est relue auprès du stockage, jamais reprise de ce qu'annonce le client.
     *
     * @return les métadonnées réelles de l'objet
     */
    public ObjectStorage.ObjectInfo verifyOwnedObject(UUID userId, UploadUsage usage, String objectKey) {
        if (!ObjectKeys.appartientA(objectKey, userId, usage)) {
            // Même message qu'un objet absent : inutile d'indiquer qu'une clé existe mais
            // appartient à quelqu'un d'autre.
            log.warn("Clé refusée pour l'utilisateur {} (usage {}) : {}", userId, usage, objectKey);
            throw new ApiException(ErrorCode.OBJECT_NOT_FOUND, "Fichier introuvable, renvoyez-le");
        }

        ObjectStorage.ObjectInfo info = storage.head(properties.uploadsBucket(), objectKey)
                .orElseThrow(() -> new ApiException(ErrorCode.OBJECT_NOT_FOUND,
                        "Fichier introuvable, renvoyez-le"));

        validator.validate(info, usage);
        return info;
    }

    /**
     * Vérifie un fichier brut puis le publie dans le bucket servi au public.
     *
     * <p>C'est le seul chemin par lequel un fichier envoyé par un client devient visible de
     * tous, et il ne s'ouvre qu'après la validation du format <strong>réel</strong> : le
     * bucket public ne doit jamais recevoir un brut dont personne n'a regardé le contenu
     * (règle 4.5, R18).
     *
     * <p>Le brut n'est pas supprimé : le ménage périodique s'en charge, et l'effacer ici
     * rendrait impossible de republier après un incident.
     *
     * @return la clé dans le bucket public, à conserver en base à la place de celle du brut
     */
    public String publier(UUID userId, UploadUsage usage, String objectKey) {
        ObjectStorage.ObjectInfo info = verifyOwnedObject(userId, usage, objectKey);

        String clePubliee = ObjectKeys.publiee(userId, usage);
        storage.copy(properties.uploadsBucket(), info.key(),
                properties.mediaBucket(), clePubliee);

        log.debug("Fichier {} publié sous {}", objectKey, clePubliee);
        return clePubliee;
    }

    private void limiterLeDebit(UUID userId) {
        if (!rateLimits.enabled()) {
            return;
        }
        RateLimiter.Decision decision = rateLimiter.tryConsume("upload:" + userId, rateLimits.uploadPerUser());
        if (!decision.allowed()) {
            log.warn("Limite d'envoi atteinte pour l'utilisateur {} ({} sur {})",
                    userId, decision.used(), decision.limit());
            throw ApiException.tooManyRequests(decision.retryAfter());
        }
    }
}
