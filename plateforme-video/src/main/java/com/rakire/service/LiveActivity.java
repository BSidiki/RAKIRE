package com.rakire.service;

import com.rakire.domain.enums.LiveActivityType;

import java.time.Instant;
import java.util.UUID;

/**
 * Événement temps réel d'un live.
 *
 * <p>Le chat d'un live n'est pas persisté — le schéma le dit dès V1 : seuls l'essentiel et
 * les sanctions vont en base. Le message voyage donc entier, contrairement aux
 * notifications et aux messages privés où seul l'identifiant circule. C'est possible ici
 * parce qu'un chat de live est <strong>public</strong> : rien de confidentiel ne transite.
 *
 * @param liveId      live concerné
 * @param type        nature de l'événement ; un seul des champs suivants est renseigné
 * @param messageId   identifiant du message de chat, engendré à la volée
 * @param auteurId    auteur du message
 * @param contenu     texte du message
 * @param viewerCount nombre de spectateurs, pour le type VIEWERS
 * @param giftSendId  envoi de cadeau, pour le type GIFT : l'abonné le recharge en base
 * @param horodatage  instant de l'événement
 */
public record LiveActivity(UUID liveId, LiveActivityType type, UUID messageId, UUID auteurId,
                           String contenu, Integer viewerCount, UUID giftSendId,
                           Instant horodatage) {

    public static LiveActivity chat(UUID liveId, UUID messageId, UUID auteurId,
                                    String contenu, Instant horodatage) {
        return new LiveActivity(liveId, LiveActivityType.CHAT, messageId, auteurId,
                contenu, null, null, horodatage);
    }

    public static LiveActivity spectateurs(UUID liveId, int combien, Instant horodatage) {
        return new LiveActivity(liveId, LiveActivityType.VIEWERS, null, null, null,
                combien, null, horodatage);
    }

    public static LiveActivity termine(UUID liveId, Instant horodatage) {
        return new LiveActivity(liveId, LiveActivityType.ENDED, null, null, null, null, null,
                horodatage);
    }

    /**
     * Un cadeau offert pendant le direct.
     *
     * <p>Seul l'identifiant voyage : l'abonné recharge l'envoi en base. Un montant recopié
     * dans un message d'animation n'aurait aucune valeur probante, et le grand livre reste
     * la seule référence.
     */
    public static LiveActivity cadeau(UUID liveId, UUID giftSendId, UUID donateurId,
                                      Instant horodatage) {
        return new LiveActivity(liveId, LiveActivityType.GIFT, null, donateurId, null, null,
                giftSendId, horodatage);
    }
}
