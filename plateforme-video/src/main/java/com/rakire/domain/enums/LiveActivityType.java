package com.rakire.domain.enums;

/**
 * Nature d'un événement de live.
 *
 * <p>Contrairement aux autres enums de ce paquet, celui-ci <strong>n'a pas de type ENUM
 * correspondant en base</strong> : les événements d'un live ne sont pas persistés, ils ne
 * font que transiter vers les spectateurs connectés.
 */
public enum LiveActivityType {
    CHAT, GIFT, VIEWERS, ENDED
}
