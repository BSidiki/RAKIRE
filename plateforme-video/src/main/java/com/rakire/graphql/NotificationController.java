package com.rakire.graphql;

import com.rakire.domain.enums.DevicePlatform;
import com.rakire.domain.enums.NotificationType;
import com.rakire.domain.notification.Notification;
import com.rakire.domain.notification.NotificationPreference;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.service.NotificationService;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Controller;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Boîte de réception et réglages des notifications. Tout y est réservé au propriétaire. */
@Controller
public class NotificationController {

    private static final int MAX_PAGE = 50;

    /** Longueur maximale d'un jeton d'appareil, alignée sur la colonne. */
    private static final int LONGUEUR_JETON = 512;

    private final NotificationService notifications;

    public NotificationController(NotificationService notifications) {
        this.notifications = notifications;
    }

    public record NotificationPage(List<Notification> items, String nextCursor, boolean hasMore) {}

    @QueryMapping
    @PreAuthorize("isAuthenticated()")
    public NotificationPage notifications(@Argument Integer first, @Argument String after,
                                          @AuthenticationPrincipal Jwt jwt) {
        Instant apresDate = null;
        Long apresId = null;
        if (after != null) {
            String[] parties = Cursors.decode(after, 2);
            apresDate = Instant.parse(parties[0]);
            apresId = Long.valueOf(parties[1]);
        }
        NotificationService.Page page = notifications.page(moi(jwt), apresDate, apresId, taille(first));
        return new NotificationPage(page.items(), page.nextCursor(), page.hasMore());
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public int markAllNotificationsRead(@AuthenticationPrincipal Jwt jwt) {
        return notifications.toutMarquerLu(moi(jwt));
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public boolean registerDevice(@Argument String token, @Argument DevicePlatform platform,
                                  @AuthenticationPrincipal Jwt jwt) {
        return notifications.enregistrerAppareil(moi(jwt), jeton(token), platform);
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public boolean unregisterDevice(@Argument String token, @AuthenticationPrincipal Jwt jwt) {
        return notifications.oublierAppareil(moi(jwt), jeton(token));
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public MeController.NotificationPreferenceView updateNotificationPreference(
            @Argument NotificationType type, @Argument boolean push, @Argument boolean inApp,
            @AuthenticationPrincipal Jwt jwt) {
        NotificationPreference reglee = notifications.reglerPreference(moi(jwt), type, push, inApp);
        // Même vue que celle exposée par Me.notificationPreferences : un seul type de
        // sortie pour un même concept, sinon les deux finiraient par diverger.
        return new MeController.NotificationPreferenceView(
                reglee.getId().getType(), reglee.isPush(), reglee.isInApp());
    }

    private static String jeton(String token) {
        String propre = token == null ? "" : token.trim();
        if (propre.isEmpty() || propre.length() > LONGUEUR_JETON) {
            throw new ApiException(ErrorCode.VALIDATION, "Jeton d'appareil invalide");
        }
        return propre;
    }

    private static int taille(Integer first) {
        if (first == null) {
            return 20;
        }
        if (first <= 0) {
            throw new ApiException(ErrorCode.VALIDATION, "Le nombre d'éléments demandé doit être positif");
        }
        return Math.min(first, MAX_PAGE);
    }

    private static UUID moi(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
