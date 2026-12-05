package com.rakire.repository;

import com.rakire.domain.enums.SuggestionStatus;
import com.rakire.domain.rakire.AllianceSuggestion;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface AllianceSuggestionRepository extends JpaRepository<AllianceSuggestion, UUID> {

    /** Une proposition en attente à la fois par personne : le comité examine des dossiers. */
    boolean existsBySuggestedByAndStatus(UUID suggestedBy, SuggestionStatus status);

    /** File des propositions, la plus ancienne d'abord. */
    @Query("select s from AllianceSuggestion s where s.status = :statut order by s.createdAt asc")
    List<AllianceSuggestion> enAttente(@Param("statut") SuggestionStatus statut, Pageable page);
}
