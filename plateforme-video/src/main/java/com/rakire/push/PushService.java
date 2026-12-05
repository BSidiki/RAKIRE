package com.rakire.push;

import com.rakire.domain.notification.DeviceToken;
import com.rakire.domain.notification.Notification;
import com.rakire.domain.notification.NotificationPreference;
import com.rakire.domain.notification.NotificationPreferenceId;
import com.rakire.domain.user.User;
import com.rakire.repository.DeviceTokenRepository;
import com.rakire.repository.NotificationPreferenceRepository;
import com.rakire.repository.UserRepository;
import com.rakire.service.NotificationTexts;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Envoie une notification déjà enregistrée aux appareils de son destinataire.
 *
 * <p>Appelé après la validation de la transaction, comme la diffusion temps réel : la ligne
 * doit exister avant qu'on en parle.
 *
 * <p><strong>Le push suit l'application.</strong> Une catégorie coupée dans l'application
 * ne produit aucune notification, donc aucun push : recevoir sur son téléphone l'annonce
 * d'un événement absent de sa boîte serait incompréhensible. Le réglage {@code push} ne
 * fait que retirer l'alerte sur l'appareil, il n'ajoute jamais.
 */
@Service
public class PushService {

    private static final Logger log = LoggerFactory.getLogger(PushService.class);

    private final PushSender sender;
    private final DeviceTokenRepository devices;
    private final NotificationPreferenceRepository preferences;
    private final UserRepository users;
    private final NotificationTexts textes;
    private final PushProperties properties;

    public PushService(PushSender sender, DeviceTokenRepository devices,
                       NotificationPreferenceRepository preferences, UserRepository users,
                       NotificationTexts textes, PushProperties properties) {
        this.sender = sender;
        this.devices = devices;
        this.preferences = preferences;
        this.users = users;
        this.textes = textes;
        this.properties = properties;
    }

    /**
     * Prévient les appareils du destinataire.
     *
     * <p>Ne lève jamais : elle est appelée depuis des opérations métier déjà terminées, et
     * un push manqué ne justifie pas de faire remonter une erreur à qui vient d'aimer une
     * vidéo.
     *
     * <p>Sa propre transaction ({@code REQUIRES_NEW}) : elle s'exécute après la validation
     * de la précédente, donc hors de toute transaction ouverte.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void envoyer(Notification notification) {
        try {
            if (!accepteLePush(notification)) {
                return;
            }
            List<DeviceToken> appareils = devices.findByUserId(notification.getRecipientId());
            if (appareils.isEmpty()) {
                return;
            }

            User destinataire = users.findById(notification.getRecipientId()).orElse(null);
            if (destinataire == null) {
                return;
            }
            String texte = textes.rediger(notification, nomDeLActeur(notification),
                    destinataire.getLanguage());

            List<String> morts = sender.send(
                    appareils.stream().map(DeviceToken::getToken).toList(),
                    new PushMessage(properties.title(), texte, aiguillage(notification)));

            oublier(appareils, morts);
        } catch (RuntimeException e) {
            log.warn("Notification push non envoyée : {}", e.toString());
        }
    }

    /**
     * Retire les jetons que le fournisseur a refusés définitivement.
     *
     * <p>Sans ce nettoyage, la table gonflerait des appareils de gens ayant désinstallé
     * l'application, et chaque notification paierait des appels voués à l'échec.
     */
    private void oublier(List<DeviceToken> appareils, List<String> morts) {
        if (morts.isEmpty()) {
            return;
        }
        appareils.stream()
                .filter(appareil -> morts.contains(appareil.getToken()))
                .forEach(devices::delete);
        log.info("{} jeton(s) d'appareil oublié(s)", morts.size());
    }

    private boolean accepteLePush(Notification notification) {
        return preferences
                .findById(new NotificationPreferenceId(notification.getRecipientId(),
                        notification.getType()))
                .map(NotificationPreference::isPush)
                .orElse(true);   // absence de réglage vaut acceptation, comme en base
    }

    private String nomDeLActeur(Notification notification) {
        UUID acteurId = notification.getActorId();
        if (acteurId == null) {
            return null;
        }
        return users.findById(acteurId)
                .map(u -> u.getDisplayName() == null || u.getDisplayName().isBlank()
                        ? u.getUsername()
                        : u.getDisplayName())
                .orElse(null);
    }

    /** De quoi ouvrir le bon écran : des identifiants, jamais de contenu. */
    private static Map<String, String> aiguillage(Notification notification) {
        Map<String, String> donnees = new HashMap<>();
        donnees.put("notificationId", String.valueOf(notification.getId()));
        donnees.put("type", notification.getType().name());
        if (notification.getTargetType() != null) {
            donnees.put("targetType", notification.getTargetType().name());
        }
        if (notification.getTargetId() != null) {
            donnees.put("targetId", notification.getTargetId().toString());
        }
        return donnees;
    }
}
