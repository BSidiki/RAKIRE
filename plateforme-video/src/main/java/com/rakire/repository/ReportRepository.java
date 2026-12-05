package com.rakire.repository;

import com.rakire.domain.enums.ReportReason;
import com.rakire.domain.enums.ReportStatus;
import com.rakire.domain.enums.TargetType;
import com.rakire.domain.moderation.Report;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface ReportRepository extends JpaRepository<Report, UUID> {

    /**
     * Un même signalement est-il déjà en attente ?
     *
     * <p>Sans ce garde-fou, signaler en boucle gonflerait le compteur d'un contenu et le
     * ferait remonter en tête de file : le signalement deviendrait une arme.
     */
    boolean existsByReporterIdAndTargetTypeAndTargetIdAndStatus(
            UUID reporterId, TargetType targetType, UUID targetId, ReportStatus status);

    /** Nombre de signalements reçus par une cible, tous auteurs confondus. */
    long countByTargetTypeAndTargetId(TargetType targetType, UUID targetId);

    /**
     * Signalements en attente dont la cible n'a encore reçu aucune analyse.
     *
     * <p>Sur la cible et non sur le signalement : dix personnes qui signalent la même vidéo
     * ne justifient pas dix appels au fournisseur.
     */
    @Query("""
           select r from Report r
           where r.status = :statut
             and not exists (select 1 from ModerationResult m
                             where m.targetType = r.targetType and m.targetId = r.targetId)
           order by r.createdAt asc
           """)
    List<Report> sansAnalyse(@Param("statut") ReportStatus statut, Pageable page);

    /**
     * Clôt les signalements encore en attente visant la même cible.
     *
     * <p>Une mise à jour en masse, et non une lecture suivie de modifications : un contenu
     * très signalé en compterait des centaines, qu'il serait absurde de charger en mémoire
     * pour leur écrire trois champs.
     *
     * <p>{@code flushAutomatically} garantit que le signalement qu'on vient de trancher est
     * déjà écrit, donc exclu du filtre sur les {@code PENDING}.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
           update Report r
           set r.status = :statut, r.reviewedBy = :moderateurId, r.reviewedAt = :maintenant
           where r.status = :enAttente
             and r.targetType = :cibleType
             and r.targetId = :cibleId
           """)
    int cloreLesAutres(@Param("cibleType") TargetType cibleType,
                       @Param("cibleId") UUID cibleId,
                       @Param("statut") ReportStatus statut,
                       @Param("enAttente") ReportStatus enAttente,
                       @Param("moderateurId") UUID moderateurId,
                       @Param("maintenant") Instant maintenant);

    /**
     * File d'attente : la protection de l'enfance d'abord, puis le plus ancien.
     *
     * <p>L'ordre n'est pas une préférence mais une règle (4.6). Le reste se traite au fil
     * de l'eau, sans quoi un signalement ancien resterait indéfiniment derrière des plus
     * récents.
     */
    @Query("""
           select r from Report r
           where r.status = :statut
           order by case when r.reason = :prioritaire then 0 else 1 end, r.createdAt asc, r.id asc
           """)
    List<Report> fileFirst(@Param("statut") ReportStatus statut,
                           @Param("prioritaire") ReportReason prioritaire,
                           Pageable page);

    /**
     * Page suivante de la file.
     *
     * <p>Le curseur porte la priorité en plus de la date : sans elle, passer d'un
     * signalement prioritaire au suivant sauterait tous les ordinaires plus anciens.
     */
    @Query("""
           select r from Report r
           where r.status = :statut
             and (case when r.reason = :prioritaire then 0 else 1 end > :apresRang
                  or (case when r.reason = :prioritaire then 0 else 1 end = :apresRang
                      and (r.createdAt > :apresDate
                           or (r.createdAt = :apresDate and r.id > :apresId))))
           order by case when r.reason = :prioritaire then 0 else 1 end, r.createdAt asc, r.id asc
           """)
    List<Report> fileAfter(@Param("statut") ReportStatus statut,
                           @Param("prioritaire") ReportReason prioritaire,
                           @Param("apresRang") int apresRang,
                           @Param("apresDate") Instant apresDate,
                           @Param("apresId") UUID apresId,
                           Pageable page);

    /** Un signalement automatique attend-il déjà sur cette cible ? Évite les doublons. */
    boolean existsByReporterIdIsNullAndTargetTypeAndTargetIdAndStatus(
            TargetType targetType, UUID targetId, ReportStatus status);
}
