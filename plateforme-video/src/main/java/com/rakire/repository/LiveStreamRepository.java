package com.rakire.repository;

import com.rakire.domain.enums.LiveStatus;
import com.rakire.domain.live.LiveStream;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LiveStreamRepository extends JpaRepository<LiveStream, UUID> {

    /**
     * Le live correspondant à cette clé de diffusion.
     *
     * <p>La recherche se fait sur le condensat : la clé en clair n'existe nulle part après
     * avoir été remise à l'hôte.
     */
    Optional<LiveStream> findByStreamKeyHash(String streamKeyHash);

    /**
     * Retient le pic de spectateurs, s'il est battu.
     *
     * <p>Une seule instruction plutôt qu'une lecture suivie d'une écriture : elle est
     * atomique, donc juste même quand deux instances comptent leurs arrivées en même temps,
     * et elle n'écrit que lorsque le record tombe — écrire à chaque arrivée mettrait la
     * table sous pression pendant les gros directs.
     *
     * <p>{@code @Transactional} est porté <strong>ici</strong> : l'appelant est un callback
     * Reactor, qui n'en a aucune. Sur le dépôt, Spring Data l'applique par son propre proxy.
     */
    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("""
           update LiveStream l set l.peakViewers = :combien
           where l.id = :liveId and l.peakViewers < :combien
           """)
    int retenirLePic(@Param("liveId") UUID liveId, @Param("combien") int combien);

    /**
     * Directs en cours, le plus récemment commencé d'abord. Seuls ceux dont la vidéo
     * circule : un direct ouvert sans image n'a rien à montrer (V10).
     *
     * <p>L'index partiel {@code idx_lives_now} porte le tri. Première page et page suivante
     * séparées : un curseur absent laisse PostgreSQL sans moyen de typer le paramètre (R29).
     */
    @Query("""
           select l from LiveStream l
           where l.status = :statut and l.playbackKey is not null
           order by l.startedAt desc, l.id desc
           """)
    List<LiveStream> enDirectFirst(@Param("statut") LiveStatus statut, Pageable page);

    /** Page suivante. Voir {@link #enDirectFirst}. */
    @Query("""
           select l from LiveStream l
           where l.status = :statut and l.playbackKey is not null
             and (l.startedAt < :apresDate
                  or (l.startedAt = :apresDate and l.id < :apresId))
           order by l.startedAt desc, l.id desc
           """)
    List<LiveStream> enDirectAfter(@Param("statut") LiveStatus statut,
                                   @Param("apresDate") Instant apresDate,
                                   @Param("apresId") UUID apresId,
                                   Pageable page);

    /** Directs dont le signal est perdu depuis avant {@code limite}. */
    List<LiveStream> findByStatusAndSignalLostAtBefore(LiveStatus statut, Instant limite);

    /** Directs ouverts avant {@code limite} sans qu'aucune image ne soit jamais arrivée. */
    List<LiveStream> findByStatusAndPlaybackKeyIsNullAndStartedAtBefore(LiveStatus statut,
                                                                       Instant limite);
}
