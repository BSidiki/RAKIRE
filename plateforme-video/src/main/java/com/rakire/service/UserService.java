package com.rakire.service;

import com.rakire.domain.common.City;
import com.rakire.domain.enums.DmPolicy;
import com.rakire.domain.enums.NotificationType;
import com.rakire.domain.enums.TargetType;
import com.rakire.domain.enums.UserStatus;
import com.rakire.domain.user.Follow;
import com.rakire.domain.user.FollowId;
import com.rakire.domain.user.User;
import com.rakire.domain.user.UserBlock;
import com.rakire.domain.user.UserBlockId;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.CityRepository;
import com.rakire.repository.FollowRepository;
import com.rakire.repository.UserBlockRepository;
import com.rakire.repository.UserRepository;
import com.rakire.storage.UploadService;
import com.rakire.storage.UploadUsage;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Abonnements, blocages et modification du profil. */
@Service
public class UserService {

    private final UserRepository users;
    private final FollowRepository follows;
    private final UserBlockRepository blocks;
    private final CityRepository cities;
    private final UploadService uploads;
    private final Clock clock;
    private final NotificationService notifications;

    public UserService(UserRepository users, FollowRepository follows, UserBlockRepository blocks,
                       CityRepository cities, UploadService uploads, Clock clock,
                       NotificationService notifications) {
        this.users = users;
        this.follows = follows;
        this.blocks = blocks;
        this.cities = cities;
        this.uploads = uploads;
        this.clock = clock;
        this.notifications = notifications;
    }

    /**
     * S'abonner. Idempotent : un second appel ne recompte pas l'abonné.
     *
     * <p>L'insertion est protégée par la clé primaire {@code (follower_id, followee_id)} et
     * un {@code ON CONFLICT DO NOTHING} ; les compteurs ne sont incrémentés que si une
     * ligne a réellement été créée. Sans cela, un double appui — banal sur une connexion
     * lente, où l'utilisateur ne voit pas tout de suite le retour — gonflerait le compteur.
     */
    @Transactional
    public User follow(UUID moi, UUID cibleId) {
        User cible = cibleActive(moi, cibleId);

        if (blocks.findBlockedEitherWayAmong(moi, List.of(cibleId)).contains(cibleId)) {
            throw new ApiException(ErrorCode.USER_BLOCKED, "Cet abonnement n'est pas possible");
        }

        int cree = follows.insertIfAbsent(moi, cibleId, Instant.now(clock));
        if (cree > 0) {
            users.addFollowerCount(cibleId, 1);
            users.addFollowingCount(moi, 1);
            // Seulement sur un abonnement réellement créé : un double appui ne doit pas
            // envoyer deux fois la même notification.
            notifications.notifier(cibleId, moi, NotificationType.NEW_FOLLOWER,
                    TargetType.USER, moi, null);
        }
        return users.findById(cibleId).orElseThrow(UserService::introuvable);
    }

    /** Se désabonner. Idempotent également : sans lien, les compteurs ne bougent pas. */
    @Transactional
    public User unfollow(UUID moi, UUID cibleId) {
        if (moi.equals(cibleId)) {
            throw new ApiException(ErrorCode.SELF_ACTION, "Action impossible sur votre propre compte");
        }
        if (follows.deleteLink(moi, cibleId) > 0) {
            users.addFollowerCount(cibleId, -1);
            users.addFollowingCount(moi, -1);
        }
        return users.findById(cibleId).orElseThrow(UserService::introuvable);
    }

    /**
     * Bloquer quelqu'un supprime les abonnements <strong>dans les deux sens</strong>.
     *
     * <p>Sans cela, la personne bloquée continuerait de voir les publications dans son fil
     * « Abonnements » : le blocage paraîtrait sans effet là où on l'attend le plus.
     */
    @Transactional
    public boolean block(UUID moi, UUID cibleId) {
        cibleActive(moi, cibleId);

        if (blocks.existsByIdBlockerIdAndIdBlockedId(moi, cibleId)) {
            return true;   // déjà bloqué : rien à faire, et surtout pas de compteur décrémenté deux fois
        }
        blocks.save(new UserBlock(new UserBlockId(moi, cibleId)));

        for (Follow lien : follows.findBothDirections(moi, cibleId)) {
            FollowId id = lien.getId();
            follows.deleteLink(id.getFollowerId(), id.getFolloweeId());
            users.addFollowerCount(id.getFolloweeId(), -1);
            users.addFollowingCount(id.getFollowerId(), -1);
        }
        return true;
    }

    /** Débloquer ne rétablit aucun abonnement : ils ont été supprimés, pas suspendus. */
    @Transactional
    public boolean unblock(UUID moi, UUID cibleId) {
        blocks.deleteLink(moi, cibleId);
        return true;
    }

    @Transactional
    public User updateProfile(UUID moi, String displayName, String bio, Integer cityId,
                              String language, DmPolicy dmPolicy, Boolean dataSaver, String avatarKey) {
        User user = users.findById(moi).orElseThrow(UserService::introuvable);

        if (displayName != null) {
            String valeur = displayName.trim();
            if (valeur.isEmpty() || valeur.length() > 60) {
                throw invalide("Le nom affiché doit faire entre 1 et 60 caractères");
            }
            user.setDisplayName(valeur);
        }
        if (bio != null) {
            String valeur = bio.trim();
            if (valeur.length() > 300) {
                throw invalide("La biographie ne peut pas dépasser 300 caractères");
            }
            user.setBio(valeur.isEmpty() ? null : valeur);
        }
        if (cityId != null) {
            City ville = cities.findById(cityId)
                    .filter(v -> v.getCountryCode().equals(user.getCountryCode()))
                    .orElseThrow(() -> invalide("Ville inconnue pour ce pays"));
            user.setCity(ville);
        }
        if (language != null && !language.isBlank()) {
            user.setLanguage(language.trim().toLowerCase(Locale.ROOT));
        }
        if (dmPolicy != null) {
            user.setDmPolicy(dmPolicy);
        }
        if (dataSaver != null) {
            user.setDataSaver(dataSaver);
        }
        if (avatarKey != null && !avatarKey.isBlank()) {
            // Le client annonce une clé du bucket privé : on vérifie qu'elle existe, qu'elle
            // lui appartient et que le fichier est réellement une image, puis on la publie.
            // C'est la clé publiée qui est conservée, jamais celle du brut : le profil est
            // servi par le CDN, qui ne voit pas le bucket privé.
            user.setAvatarKey(uploads.publier(moi, UploadUsage.AVATAR, avatarKey.trim()));
        }
        return user;
    }

    private User cibleActive(UUID moi, UUID cibleId) {
        if (moi.equals(cibleId)) {
            throw new ApiException(ErrorCode.SELF_ACTION, "Action impossible sur votre propre compte");
        }
        User cible = users.findById(cibleId).orElseThrow(UserService::introuvable);
        if (cible.getStatus() != UserStatus.ACTIVE) {
            throw introuvable();   // un compte suspendu ne se distingue pas d'un compte inexistant
        }
        return cible;
    }

    private static ApiException introuvable() {
        return new ApiException(ErrorCode.NOT_FOUND, "Ce compte est introuvable");
    }

    private static ApiException invalide(String message) {
        return new ApiException(ErrorCode.VALIDATION, message);
    }
}
