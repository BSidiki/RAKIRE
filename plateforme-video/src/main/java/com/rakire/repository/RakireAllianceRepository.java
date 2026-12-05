package com.rakire.repository;

import com.rakire.domain.rakire.RakireAlliance;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface RakireAllianceRepository extends JpaRepository<RakireAlliance, Integer> {

    /**
     * Alliances reconnues, groupes compris.
     *
     * <p>{@code join fetch} : les deux groupes sont chargés avec l'alliance. Sans cela,
     * {@code open-in-view} étant désactivé, les lire depuis un {@code @SchemaMapping}
     * échouerait — et les charger un par un ferait deux requêtes par alliance.
     */
    @Query("select a from RakireAlliance a join fetch a.groupA join fetch a.groupB where a.active = true")
    List<RakireAlliance> findActiveWithGroups();

    /**
     * Tout le catalogue, actives ou non, pour le comité. Les alliances en attente de
     * validation d'abord : c'est le travail à faire.
     */
    @Query("""
           select a from RakireAlliance a join fetch a.groupA join fetch a.groupB
           order by a.active asc, a.id desc
           """)
    List<RakireAlliance> findAllWithGroups();

    /** Les mêmes, par identifiants, pour le chargement par lots. */
    @Query("select a from RakireAlliance a join fetch a.groupA join fetch a.groupB where a.id in :ids")
    List<RakireAlliance> findWithGroups(@Param("ids") Collection<Integer> ids);
}
