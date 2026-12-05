package com.rakire.service;

import com.rakire.domain.enums.NotificationType;
import com.rakire.domain.notification.Notification;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Map;

/**
 * Rédige le texte affichable d'une notification.
 *
 * <p><strong>Le texte n'est pas stocké</strong>, il est composé à la lecture. L'écrire en
 * base au moment de la création figerait deux choses qu'on veut pouvoir changer : la langue
 * du destinataire — qu'il peut modifier après coup — et la formulation elle-même, qu'on ne
 * pourrait plus corriger sans réécrire l'historique de tout le monde.
 *
 * <p>Les libellés vivent dans {@code messages_*.properties}, si bien qu'ajouter le mooré ou
 * le dioula sera un fichier de plus et pas une ligne de code. Une langue sans traduction
 * retombe sur le français, langue officielle du Burkina : mieux vaut une phrase comprise de
 * la plupart qu'une clé technique affichée telle quelle.
 */
@Component
public class NotificationTexts {

    private static final Locale DEFAUT = Locale.FRENCH;

    private final MessageSource messages;

    public NotificationTexts(MessageSource messages) {
        this.messages = messages;
    }

    /**
     * @param notification la notification à rédiger
     * @param acteurNom    nom d'affichage de l'auteur de l'action, ou {@code null}
     * @param langue       langue du destinataire, telle qu'enregistrée sur son compte
     */
    public String rediger(Notification notification, String acteurNom, String langue) {
        int autres = autres(notification.getData());
        Object[] arguments = {
                acteurNom == null ? "" : acteurNom,
                extrait(notification.getData()),
                autres,
        };
        // Un groupe de likes (R28) a sa propre phrase : « Kouka et 2 autres personnes… ».
        String cle = autres > 0 && notification.getType() == NotificationType.LIKE
                ? "notification.like.groupe"
                : cle(notification.getType());
        return messages.getMessage(cle, arguments, locale(langue));
    }

    private static String cle(NotificationType type) {
        return "notification." + type.name().toLowerCase(Locale.ROOT);
    }

    private static Locale locale(String langue) {
        return langue == null || langue.isBlank() ? DEFAUT : Locale.forLanguageTag(langue);
    }

    /**
     * Donnée d'appoint déposée par le service émetteur : extrait d'un commentaire, montant
     * d'un cadeau, titre d'un événement. Absente pour la plupart des types.
     */
    /** Nombre d'autres personnes dans un groupe de likes ; 0 hors groupe. */
    private static int autres(Map<String, Object> data) {
        if (data == null || !(data.get("total") instanceof Number total)) {
            return 0;
        }
        return Math.max(0, total.intValue() - 1);
    }

    private static String extrait(Map<String, Object> data) {
        if (data == null) {
            return "";
        }
        Object valeur = data.get("extrait");
        return valeur == null ? "" : valeur.toString();
    }
}
