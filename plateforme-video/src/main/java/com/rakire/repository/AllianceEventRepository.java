package com.rakire.repository;

import com.rakire.domain.rakire.AllianceEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Journal des décisions sur les alliances, en <strong>ajout seul</strong>.
 *
 * <p>Aucune méthode de modification ni de suppression n'est exposée, et il ne faut pas en
 * ajouter : on ne réécrit pas l'historique d'une décision culturelle.
 */
public interface AllianceEventRepository extends JpaRepository<AllianceEvent, Long> {

    List<AllianceEvent> findByAllianceIdOrderByCreatedAtDesc(Integer allianceId);
}
