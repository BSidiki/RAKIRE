package com.rakire.domain.enums;

/**
 * Opérateurs Mobile Money acceptés.
 *
 * <p>Contrairement à la plupart des enums de ce paquet, celui-ci <strong>n'a pas de type
 * ENUM en base</strong> : les colonnes {@code payments.provider} et {@code payouts.provider}
 * sont des {@code VARCHAR}. C'est volontaire — ajouter un opérateur ne doit pas demander
 * une migration de schéma, seulement une implémentation de plus.
 */
public enum MobileMoneyProvider {
    ORANGE_MONEY, MOOV_MONEY
}
