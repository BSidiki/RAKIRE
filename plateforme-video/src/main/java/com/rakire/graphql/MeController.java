package com.rakire.graphql;

import com.rakire.domain.enums.NotificationType;
import com.rakire.domain.monetization.Wallet;
import com.rakire.domain.notification.NotificationPreference;
import com.rakire.domain.user.User;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.NotificationPreferenceRepository;
import com.rakire.repository.NotificationRepository;
import com.rakire.repository.UserRepository;
import com.rakire.repository.WalletRepository;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Controller;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Le type GraphQL "Me" est porté par l'entité User : phone, birthDate, language, dmPolicy
 * et dataSaver sont lus directement sur l'entité ; les autres champs sont résolus ici.
 */
@Controller
public class MeController {

    public record NotificationPreferenceView(NotificationType type, boolean push, boolean inApp) {}

    private final UserRepository users;
    private final WalletRepository wallets;
    private final NotificationRepository notifications;
    private final NotificationPreferenceRepository preferences;

    public MeController(UserRepository users, WalletRepository wallets,
                        NotificationRepository notifications, NotificationPreferenceRepository preferences) {
        this.users = users;
        this.wallets = wallets;
        this.notifications = notifications;
        this.preferences = preferences;
    }

    /** Null pour un visiteur anonyme. */
    @QueryMapping
    public User me(@AuthenticationPrincipal Jwt jwt) {
        if (jwt == null) {
            return null;
        }
        return users.findById(UUID.fromString(jwt.getSubject())).orElse(null);
    }

    @SchemaMapping(typeName = "Me", field = "user")
    public User user(User me) {
        return me;
    }

    /**
     * Le portefeuille est créé avec le compte, dans la même transaction. Un compte qui n'en
     * a pas — reprise de données, script d'administration — reçoit un code exploitable
     * plutôt qu'une erreur technique opaque (R9). On n'en crée pas un à la volée : une
     * lecture ne doit pas écrire, surtout pas dans ce qui touche à l'argent.
     */
    @SchemaMapping(typeName = "Me", field = "wallet")
    public Wallet wallet(User me) {
        return wallets.findById(me.getId())
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND,
                        "Portefeuille introuvable pour ce compte"));
    }

    @SchemaMapping(typeName = "Me", field = "unreadNotificationCount")
    public int unreadNotificationCount(User me) {
        return (int) Math.min(Integer.MAX_VALUE, notifications.countByRecipientIdAndReadAtIsNull(me.getId()));
    }

    /** Toutes les catégories, avec les valeurs par défaut quand l'utilisateur n'a rien réglé. */
    @SchemaMapping(typeName = "Me", field = "notificationPreferences")
    public List<NotificationPreferenceView> notificationPreferences(User me) {
        Map<NotificationType, NotificationPreference> stored = preferences.findByIdUserId(me.getId()).stream()
                .collect(Collectors.toMap(p -> p.getId().getType(), Function.identity()));
        return Arrays.stream(NotificationType.values())
                .map(type -> {
                    NotificationPreference p = stored.get(type);
                    return p == null
                            ? new NotificationPreferenceView(type, true, true)
                            : new NotificationPreferenceView(type, p.isPush(), p.isInApp());
                })
                .toList();
    }
}
