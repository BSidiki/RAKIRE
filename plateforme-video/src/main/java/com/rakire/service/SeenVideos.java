package com.rakire.service;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;

/**
 * Mémoire des vidéos déjà vues par un spectateur, pour ne pas les lui reproposer.
 *
 * <p>Volontairement hors de la base : {@code view_events} est partitionnée et volumineuse,
 * et l'interroger à chaque page du fil coûterait plus cher que le classement lui-même
 * (R25). Cette mémoire est un cache — la perdre ne fait que remontrer quelques vidéos,
 * jamais perdre une donnée.
 *
 * <p>Deux implémentations, choisies par {@code app.redis.enabled} : {@link RedisSeenVideos}
 * et {@link AucuneMemoireDesVues}, qui ne retient rien.
 */
public interface SeenVideos {

    /** Retient que ce spectateur a vu ces vidéos. */
    void marquer(UUID spectateur, Collection<UUID> videos);

    /**
     * Vidéos vues récemment par ce spectateur.
     *
     * <p>Peut être vide sans que cela signifie « rien vu » : l'entrée expire, et la
     * mémoire peut être indisponible. L'appelant doit s'en accommoder.
     */
    Set<UUID> dejaVues(UUID spectateur);
}
