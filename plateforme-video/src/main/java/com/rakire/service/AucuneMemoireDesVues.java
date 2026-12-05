package com.rakire.service;

import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;

/**
 * Ne retient rien : le fil peut reproposer une vidéo déjà vue.
 *
 * <p>Comportement par défaut, sans Redis. Une mémoire locale à l'instance serait pire
 * qu'aucune : derrière un répartiteur de charge, le spectateur changerait de serveur d'une
 * page à l'autre et le fil se contredirait, cachant une vidéo puis la remontrant.
 */
@Component
public class AucuneMemoireDesVues implements SeenVideos {

    @Override
    public void marquer(UUID spectateur, Collection<UUID> videos) {
        // Rien à faire : c'est le comportement assumé quand Redis n'est pas branché.
    }

    @Override
    public Set<UUID> dejaVues(UUID spectateur) {
        return Set.of();
    }
}
