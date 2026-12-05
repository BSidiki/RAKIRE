package com.rakire.service;

import java.util.UUID;

/**
 * Relations entre le visiteur connecté et un profil affiché.
 *
 * <p>Les trois champs GraphQL {@code isFollowedByMe}, {@code followsMe} et
 * {@code canMessage} dérivent tous de ces mêmes informations : les regrouper évite de
 * répéter trois fois les mêmes requêtes pour une même page.
 *
 * @param followedByMe     le visiteur suit ce profil
 * @param followsMe        ce profil suit le visiteur
 * @param blockedEitherWay un blocage existe, dans un sens ou dans l'autre
 */
public record UserRelations(boolean followedByMe, boolean followsMe, boolean blockedEitherWay) {

    /** Ce que voit un visiteur anonyme, ou un utilisateur regardant son propre profil. */
    public static final UserRelations AUCUNE = new UserRelations(false, false, false);

    public boolean mutual() {
        return followedByMe && followsMe;
    }

    /** Clé de chargement par lots : le visiteur est constant sur une requête, la cible varie. */
    public record Key(UUID viewerId, UUID targetId) {
    }
}
