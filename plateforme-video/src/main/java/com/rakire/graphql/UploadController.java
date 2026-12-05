package com.rakire.graphql;

import com.rakire.storage.ObjectStorage;
import com.rakire.storage.StorageProperties;
import com.rakire.storage.UploadService;
import com.rakire.storage.UploadUsage;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Controller;

import java.time.Instant;
import java.util.UUID;

/**
 * Délivrance des URL d'envoi présignées.
 *
 * <p>Les fichiers binaires ne transitent jamais par GraphQL (règle du CLAUDE.md) :
 * l'application demande ici une autorisation, envoie directement au stockage, puis renvoie
 * la clé obtenue dans la mutation de création.
 */
@Controller
public class UploadController {

    /** Type GraphQL UploadTicket. */
    public record UploadTicket(String uploadUrl, String objectKey, Instant expiresAt, long maxSizeBytes) {

        static UploadTicket de(ObjectStorage.PresignedUpload envoi) {
            return new UploadTicket(envoi.url().toString(), envoi.key(),
                    envoi.expiresAt(), envoi.maxSizeBytes());
        }
    }

    private final UploadService uploads;
    private final StorageProperties properties;

    public UploadController(UploadService uploads, StorageProperties properties) {
        this.uploads = uploads;
        this.properties = properties;
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public UploadTicket requestVideoUpload(@Argument String contentType, @Argument Long sizeBytes,
                                           @AuthenticationPrincipal Jwt jwt) {
        return ticket(UploadUsage.VIDEO, contentType, sizeBytes, jwt);
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public UploadTicket requestEventCoverUpload(@Argument String contentType,
                                                @Argument Long sizeBytes,
                                                @AuthenticationPrincipal Jwt jwt) {
        return ticket(UploadUsage.EVENT_COVER, contentType, sizeBytes, jwt);
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public UploadTicket requestAvatarUpload(@Argument String contentType, @Argument Long sizeBytes,
                                            @AuthenticationPrincipal Jwt jwt) {
        return ticket(UploadUsage.AVATAR, contentType, sizeBytes, jwt);
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public UploadTicket requestMessageMediaUpload(@Argument String contentType, @Argument Long sizeBytes,
                                                  @AuthenticationPrincipal Jwt jwt) {
        return ticket(UploadUsage.MESSAGE_MEDIA, contentType, sizeBytes, jwt);
    }

    /**
     * {@code sizeBytes} est facultatif pour l'avatar et les médias de message, afin de rester
     * compatible avec les clients déjà publiés. Sans lui, la taille ne peut pas être imposée
     * au moment de l'envoi : on autorise alors la taille maximale de l'usage, et c'est la
     * vérification après envoi qui tranche.
     */
    private UploadTicket ticket(UploadUsage usage, String contentType, Long sizeBytes, Jwt jwt) {
        long taille = sizeBytes != null ? sizeBytes : properties.rules(usage).maxSize().toBytes();
        UUID moi = UUID.fromString(jwt.getSubject());
        return UploadTicket.de(uploads.authorize(moi, usage, contentType, taille));
    }
}
