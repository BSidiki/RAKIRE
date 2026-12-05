package com.rakire.repository;

import com.rakire.domain.notification.Notification;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    Slice<Notification> findByRecipientIdOrderByCreatedAtDesc(UUID recipientId, Pageable page);

    long countByRecipientIdAndReadAtIsNull(UUID recipientId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Notification n set n.readAt = :now where n.recipientId = :userId and n.readAt is null")
    int markAllRead(@Param("userId") UUID userId, @Param("now") Instant now);

    /**
     * Première page de la boîte de réception, de la plus récente à la plus ancienne.
     *
     * <p>L'index {@code idx_notifications_inbox} porte le tri.
     */
    @Query("""
           select n from Notification n
           where n.recipientId = :userId
           order by n.createdAt desc, n.id desc
           """)
    List<Notification> findFirstPage(@Param("userId") UUID userId, Pageable page);

    /**
     * Page suivante.
     *
     * <p>Curseur sur {@code (createdAt, id)} et non sur un décalage : deux notifications
     * peuvent naître dans la même milliseconde, et une notification qui arrive pendant la
     * consultation décalerait tout un OFFSET, faisant réapparaître une ligne déjà lue.
     * L'identifiant départage.
     *
     * <p>Requête distincte de la première page, et non un {@code :apresDate is null} :
     * PostgreSQL ne sait pas typer un paramètre isolé dans un test de nullité et refuse la
     * requête à l'exécution.
     */
    @Query("""
           select n from Notification n
           where n.recipientId = :userId
             and (n.createdAt < :apresDate
                  or (n.createdAt = :apresDate and n.id < :apresId))
           order by n.createdAt desc, n.id desc
           """)
    List<Notification> findPageAfter(@Param("userId") UUID userId,
                                     @Param("apresDate") Instant apresDate,
                                     @Param("apresId") Long apresId,
                                     Pageable page);

    /** Le groupe de likes encore non lu d'une vidéo, s'il y en a un (R28). */
    java.util.Optional<Notification> findFirstByRecipientIdAndTypeAndTargetIdAndReadAtIsNull(
            UUID recipientId, com.rakire.domain.enums.NotificationType type, UUID targetId);

    /** Cette personne a-t-elle déjà provoqué cette notification récemment ? (R28) */
    boolean existsByRecipientIdAndActorIdAndTypeAndTargetIdAndCreatedAtAfter(
            UUID recipientId, UUID actorId, com.rakire.domain.enums.NotificationType type,
            UUID targetId, java.time.Instant depuis);
}
