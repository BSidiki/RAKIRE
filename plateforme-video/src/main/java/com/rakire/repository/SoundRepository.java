package com.rakire.repository;

import com.rakire.domain.enums.ContentStatus;
import com.rakire.domain.sound.Sound;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface SoundRepository extends JpaRepository<Sound, UUID> {

    /**
     * Sons les plus repris, première page.
     *
     * <p>L'index partiel {@code idx_sounds_trending} porte le tri. Comme partout, première
     * page et pages suivantes sont deux requêtes distinctes : un paramètre de curseur
     * absent laisse PostgreSQL sans moyen d'en déduire le type (R29).
     */
    @Query("""
           select s from Sound s
           where s.status = :statut
           order by s.useCount desc, s.id desc
           """)
    List<Sound> trendingFirst(@Param("statut") ContentStatus statut, Pageable page);

    /** Page suivante des tendances. Voir {@link #trendingFirst}. */
    @Query("""
           select s from Sound s
           where s.status = :statut
             and (s.useCount < :apresCompte
                  or (s.useCount = :apresCompte and s.id < :apresId))
           order by s.useCount desc, s.id desc
           """)
    List<Sound> trendingAfter(@Param("statut") ContentStatus statut,
                              @Param("apresCompte") int apresCompte,
                              @Param("apresId") UUID apresId,
                              Pageable page);

    /**
     * Recherche par titre ou par artiste.
     *
     * <p>Comparaison en minuscules sur un préfixe : sans index adapté, un {@code %terme%}
     * imposerait un parcours complet de la table à chaque frappe.
     */
    @Query("""
           select s from Sound s
           where s.status = :statut
             and (lower(s.title) like :prefixe or lower(s.artistName) like :prefixe)
           order by s.useCount desc, s.id desc
           """)
    List<Sound> searchFirst(@Param("prefixe") String prefixe,
                            @Param("statut") ContentStatus statut,
                            Pageable page);

    /** Page suivante de la recherche. */
    @Query("""
           select s from Sound s
           where s.status = :statut
             and (lower(s.title) like :prefixe or lower(s.artistName) like :prefixe)
             and (s.useCount < :apresCompte
                  or (s.useCount = :apresCompte and s.id < :apresId))
           order by s.useCount desc, s.id desc
           """)
    List<Sound> searchAfter(@Param("prefixe") String prefixe,
                            @Param("statut") ContentStatus statut,
                            @Param("apresCompte") int apresCompte,
                            @Param("apresId") UUID apresId,
                            Pageable page);

    /**
     * Ajuste le nombre de vidéos qui reprennent ce son.
     *
     * <p>{@code greatest(..., 0)} : le compteur est dénormalisé et ne doit jamais devenir
     * négatif, même si une suppression se rejoue.
     *
     * <p>Rafraîchit la session, sans quoi la mutation qui suit renverrait l'ancienne valeur.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Sound s set s.useCount = greatest(s.useCount + :delta, 0) where s.id = :id")
    int addUseCount(@Param("id") UUID id, @Param("delta") int delta);
}
