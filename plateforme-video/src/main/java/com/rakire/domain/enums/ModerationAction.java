package com.rakire.domain.enums;

/**
 * Décision prise par un modérateur sur un signalement.
 *
 * <p>Sans équivalent en base : c'est un ordre donné, pas un état conservé. Sa trace vit
 * dans {@code moderation_results} et dans le statut de ce qui a été modéré.
 */
public enum ModerationAction {

    /** Signalement examiné, rien à reprocher. */
    NO_ACTION,
    /** Le contenu est masqué mais reste en base : les signalements y font référence. */
    HIDE_CONTENT,
    /** Le contenu est retiré. */
    REMOVE_CONTENT,
    SUSPEND_USER,
    BAN_USER,
    /** Coupe un direct en cours. */
    TERMINATE_LIVE
}
