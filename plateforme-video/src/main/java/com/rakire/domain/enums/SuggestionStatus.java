package com.rakire.domain.enums;

/**
 * État d'une proposition d'alliance.
 *
 * <p>{@code ACCEPTED} ne veut pas dire « publiée » : la proposition est retenue, et un
 * modérateur crée ensuite l'alliance à la main. Aucun chemin ne publie automatiquement.
 */
public enum SuggestionStatus {
    PENDING, ACCEPTED, REJECTED
}
