package com.rakire.graphql;

import com.rakire.domain.notification.Notification;
import com.rakire.domain.user.User;
import com.rakire.media.MediaUrls;
import com.rakire.service.NotificationTexts;
import org.dataloader.DataLoader;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Champs du type GraphQL Notification qui ne correspondent pas directement à une colonne.
 *
 * <p>L'entité ne porte que des identifiants — table à fort volume, pas de relation JPA — et
 * un {@code data} JSONB pour les informations d'appoint.
 *
 * <p>{@code actor} et {@code text} passent par le {@code DataLoader} des utilisateurs :
 * résolus un par un, ils ajouteraient deux requêtes par ligne, soit quarante sur une page
 * de vingt notifications (R6). Le destinataire est le même sur toute la page, donc le
 * chargeur le dédoublonne en une seule clé.
 */
@Controller
public class NotificationFieldsController {

    private final MediaUrls mediaUrls;
    private final NotificationTexts textes;

    public NotificationFieldsController(MediaUrls mediaUrls, NotificationTexts textes) {
        this.mediaUrls = mediaUrls;
        this.textes = textes;
    }

    @SchemaMapping(typeName = "Notification", field = "actor")
    public CompletableFuture<User> actor(Notification notification,
                                         DataLoader<UUID, User> usersById) {
        return notification.getActorId() == null
                ? CompletableFuture.completedFuture(null)
                : usersById.load(notification.getActorId());
    }

    @SchemaMapping(typeName = "Notification", field = "read")
    public boolean read(Notification notification) {
        return notification.getReadAt() != null;
    }

    /**
     * Texte composé à la lecture, dans la langue du destinataire.
     *
     * <p>Il n'est pas stocké : l'écrire à la création figerait la langue — que
     * l'utilisateur peut changer ensuite — et la formulation, qu'on ne pourrait plus
     * corriger sans réécrire l'historique de tout le monde.
     */
    @SchemaMapping(typeName = "Notification", field = "text")
    public CompletableFuture<String> text(Notification notification,
                                          DataLoader<UUID, User> usersById) {
        CompletableFuture<User> acteur = notification.getActorId() == null
                ? CompletableFuture.completedFuture(null)
                : usersById.load(notification.getActorId());
        CompletableFuture<User> destinataire = usersById.load(notification.getRecipientId());

        return acteur.thenCombine(destinataire, (auteur, lecteur) -> textes.rediger(
                notification, nom(auteur), lecteur == null ? null : lecteur.getLanguage()));
    }

    @SchemaMapping(typeName = "Notification", field = "imageUrl")
    public String imageUrl(Notification notification) {
        return mediaUrls.url(string(notification.getData(), "imageKey"));
    }

    /** Le nom d'affichage est facultatif ; l'identifiant public prend le relais. */
    private static String nom(User utilisateur) {
        if (utilisateur == null) {
            return null;
        }
        String affiche = utilisateur.getDisplayName();
        return affiche == null || affiche.isBlank() ? utilisateur.getUsername() : affiche;
    }

    private static String string(Map<String, Object> data, String key) {
        if (data == null) {
            return null;
        }
        Object value = data.get(key);
        return value == null ? null : value.toString();
    }
}
