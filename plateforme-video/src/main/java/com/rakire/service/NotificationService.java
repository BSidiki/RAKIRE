package com.rakire.service;

import com.rakire.domain.enums.DevicePlatform;
import com.rakire.domain.enums.NotificationType;
import com.rakire.domain.enums.TargetType;
import com.rakire.domain.notification.DeviceToken;
import com.rakire.domain.notification.Notification;
import com.rakire.domain.notification.NotificationPreference;
import com.rakire.domain.notification.NotificationPreferenceId;
import com.rakire.repository.DeviceTokenRepository;
import com.rakire.repository.NotificationPreferenceRepository;
import com.rakire.repository.NotificationRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Création, lecture et réglages des notifications. */
@Service
public class NotificationService {

    private final NotificationRepository notifications;
    private final NotificationPreferenceRepository preferences;
    private final DeviceTokenRepository devices;
    private final NotificationPublisher publisher;
    private final com.rakire.push.PushService push;
    private final Clock clock;

    public NotificationService(NotificationRepository notifications,
                               NotificationPreferenceRepository preferences,
                               DeviceTokenRepository devices,
                               NotificationPublisher publisher,
                               com.rakire.push.PushService push,
                               Clock clock) {
        this.notifications = notifications;
        this.preferences = preferences;
        this.devices = devices;
        this.publisher = publisher;
        this.push = push;
        this.clock = clock;
    }

    /** Une page de notifications, la plus récente d'abord. */
    public record Page(List<Notification> items, String nextCursor, boolean hasMore) {}

    /**
     * Enregistre une notification et la diffuse aux abonnements ouverts.
     *
     * <p><strong>Silencieuse par conception</strong> : elle ne lève rien et ne renvoie rien.
     * Elle est appelée depuis des opérations métier — s'abonner, aimer, commenter — dont le
     * succès ne doit dépendre en aucune façon de la notification. Faire échouer un like
     * parce qu'une notification n'a pas pu être écrite serait absurde.
     *
     * <p>Deux cas sont écartés en silence : se notifier soi-même, et un destinataire qui a
     * désactivé cette catégorie.
     *
     * <p>La diffusion est repoussée <strong>après la validation de la transaction</strong>.
     * Une autre instance recharge la ligne en base pour la distribuer (R26) et ne la
     * trouverait pas encore si l'on publiait depuis la transaction ouverte. Le défaut
     * serait invisible en mono-instance, où la mémoire suffit, et n'apparaîtrait qu'en
     * production.
     */
    @Transactional
    public void notifier(UUID destinataire, UUID acteur, NotificationType type,
                         TargetType cibleType, UUID cibleId, Map<String, Object> data) {
        if (destinataire == null || destinataire.equals(acteur) || !accepte(destinataire, type)) {
            return;
        }

        Notification notification = new Notification();
        notification.setRecipientId(destinataire);
        notification.setActorId(acteur);
        notification.setType(type);
        notification.setTargetType(cibleType);
        notification.setTargetId(cibleId);
        notification.setData(data);
        Notification enregistree = notifications.save(notification);

        apresValidation(() -> {
            publisher.publish(enregistree);
            // Les deux après validation, et le push en second : il sort du processus et
            // peut prendre du temps, alors que la diffusion locale est immédiate.
            push.envoyer(enregistree);
        });
    }

    /** Nombre d'acteurs gardés dans un groupe de likes ; au-delà, seul le total grandit. */
    static final int ACTEURS_GARDES = 50;

    /**
     * Un like sur une vidéo : regroupé, jamais répété (R28).
     *
     * <p>Aimer, retirer, ré-aimer en boucle produisait une notification — et un push — à
     * chaque tour : un moyen de nuisance gratuit contre ceux qui publient. Désormais :
     * <ul>
     *   <li>tant que la notification n'est pas lue, les likes d'une même vidéo s'y
     *       <strong>regroupent</strong> (« Kouka et 2 autres personnes ont aimé votre
     *       vidéo »), sans nouveau push ;</li>
     *   <li>une même personne ne compte qu'une fois dans le groupe, et ne relance pas de
     *       notification pour la même vidéo avant 24 heures.</li>
     * </ul>
     * Le groupe garde sa place dans la boîte : le remonter à chaque like le rendrait
     * lui-même envahissant.
     */
    @Transactional
    public void notifierUnLike(UUID destinataire, UUID acteur, UUID videoId) {
        if (destinataire == null || destinataire.equals(acteur)
                || !accepte(destinataire, NotificationType.LIKE)) {
            return;
        }
        var groupe = notifications.findFirstByRecipientIdAndTypeAndTargetIdAndReadAtIsNull(
                destinataire, NotificationType.LIKE, videoId);
        if (groupe.isPresent()) {
            Notification n = groupe.get();
            Map<String, Object> data = new java.util.HashMap<>(
                    n.getData() == null ? Map.of() : n.getData());
            List<String> acteurs = new java.util.ArrayList<>(acteursDe(data, n.getActorId()));
            if (acteurs.contains(acteur.toString())) {
                return;
            }
            if (acteurs.size() < ACTEURS_GARDES) {
                acteurs.add(acteur.toString());
            }
            data.put("acteurs", acteurs);
            data.put("total", totalDe(data) + 1);
            n.setData(data);
            n.setActorId(acteur);
            return;
        }
        if (notifications.existsByRecipientIdAndActorIdAndTypeAndTargetIdAndCreatedAtAfter(
                destinataire, acteur, NotificationType.LIKE, videoId,
                java.time.Instant.now(clock).minus(java.time.Duration.ofHours(24)))) {
            return;
        }
        notifier(destinataire, acteur, NotificationType.LIKE, TargetType.VIDEO, videoId,
                Map.of("acteurs", List.of(acteur.toString()), "total", 1));
    }

    @SuppressWarnings("unchecked")
    private static List<String> acteursDe(Map<String, Object> data, UUID premier) {
        Object valeur = data.get("acteurs");
        if (valeur instanceof List<?> liste) {
            return (List<String>) liste;
        }
        return premier == null ? List.of() : List.of(premier.toString());
    }

    private static int totalDe(Map<String, Object> data) {
        Object valeur = data.get("total");
        return valeur instanceof Number n ? n.intValue() : 1;
    }

    @Transactional(readOnly = true)
    public Page page(UUID moi, Instant apresDate, Long apresId, int taille) {
        PageRequest page = PageRequest.of(0, taille + 1);
        List<Notification> trouvees = apresDate == null
                ? notifications.findFirstPage(moi, page)
                : notifications.findPageAfter(moi, apresDate, apresId, page);

        boolean encore = trouvees.size() > taille;
        List<Notification> items = encore ? trouvees.subList(0, taille) : trouvees;
        if (items.isEmpty()) {
            return new Page(List.of(), null, false);
        }
        Notification derniere = items.get(items.size() - 1);
        String suivant = encore
                ? com.rakire.graphql.Cursors.encode(derniere.getCreatedAt(), derniere.getId())
                : null;
        return new Page(List.copyOf(items), suivant, encore);
    }

    /** @return le nombre de notifications effectivement marquées comme lues */
    @Transactional
    public int toutMarquerLu(UUID moi) {
        return notifications.markAllRead(moi, Instant.now(clock));
    }

    /**
     * Enregistre le jeton d'un appareil pour les notifications push.
     *
     * <p>Le jeton est unique en base et peut <strong>changer de propriétaire</strong> :
     * sur un téléphone partagé ou revendu, le même jeton revient avec un autre compte. On
     * réaffecte donc la ligne existante plutôt que d'insérer, faute de quoi la contrainte
     * d'unicité ferait échouer la connexion du nouvel utilisateur.
     */
    @Transactional
    public boolean enregistrerAppareil(UUID moi, String jeton, DevicePlatform plateforme) {
        DeviceToken appareil = devices.findByToken(jeton).orElseGet(DeviceToken::new);
        appareil.setToken(jeton);
        appareil.setUserId(moi);
        appareil.setPlatform(plateforme);
        appareil.setLastSeen(Instant.now(clock));
        devices.save(appareil);
        return true;
    }

    /**
     * Oublie un jeton d'appareil, à la déconnexion.
     *
     * <p>Restreint au propriétaire : sans cette vérification, n'importe qui connaissant un
     * jeton couperait les notifications de son propriétaire.
     */
    @Transactional
    public boolean oublierAppareil(UUID moi, String jeton) {
        return devices.findByToken(jeton)
                .filter(appareil -> moi.equals(appareil.getUserId()))
                .map(appareil -> {
                    devices.delete(appareil);
                    return true;
                })
                .orElse(false);
    }

    /** Réglages de l'utilisateur, une ligne par catégorie effectivement modifiée. */
    @Transactional(readOnly = true)
    public List<NotificationPreference> preferences(UUID moi) {
        return preferences.findByIdUserId(moi);
    }

    @Transactional
    public NotificationPreference reglerPreference(UUID moi, NotificationType type,
                                                   boolean push, boolean inApp) {
        NotificationPreference preference = preferences
                .findById(new NotificationPreferenceId(moi, type))
                .orElseGet(() -> {
                    NotificationPreference creee = new NotificationPreference();
                    creee.setId(new NotificationPreferenceId(moi, type));
                    return creee;
                });
        preference.setPush(push);
        preference.setInApp(inApp);
        return preferences.save(preference);
    }

    /**
     * Le destinataire accepte-t-il cette catégorie dans l'application ?
     *
     * <p>Absence de ligne vaut acceptation : les réglages ne sont écrits que lorsque
     * l'utilisateur en change un, et le défaut en base est {@code true}.
     */
    private boolean accepte(UUID destinataire, NotificationType type) {
        return preferences.findById(new NotificationPreferenceId(destinataire, type))
                .map(NotificationPreference::isInApp)
                .orElse(true);
    }

    /** Exécute après la validation, ou tout de suite s'il n'y a pas de transaction. */
    private static void apresValidation(Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            action.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }
}
