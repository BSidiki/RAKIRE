package com.rakire.repository;

import com.rakire.domain.enums.ContentStatus;
import com.rakire.domain.messaging.Message;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface MessageRepository extends JpaRepository<Message, UUID> {

    /**
     * Messages d'une conversation, du plus récent au plus ancien.
     *
     * <p>Les messages masqués par la modération sont écartés. L'index
     * {@code idx_messages_conv} porte le tri.
     *
     * <p>Première page et page suivante séparées : un curseur absent laisse PostgreSQL sans
     * moyen de typer le paramètre (R29).
     */
    @Query("""
           select m from Message m
           where m.conversation.id = :conversationId
             and m.status = :statut
           order by m.createdAt desc, m.id desc
           """)
    List<Message> pageFirst(@Param("conversationId") UUID conversationId,
                            @Param("statut") ContentStatus statut,
                            Pageable page);

    /** Page suivante. Voir {@link #pageFirst}. */
    @Query("""
           select m from Message m
           where m.conversation.id = :conversationId
             and m.status = :statut
             and (m.createdAt < :apresDate
                  or (m.createdAt = :apresDate and m.id < :apresId))
           order by m.createdAt desc, m.id desc
           """)
    List<Message> pageAfter(@Param("conversationId") UUID conversationId,
                            @Param("statut") ContentStatus statut,
                            @Param("apresDate") Instant apresDate,
                            @Param("apresId") UUID apresId,
                            Pageable page);

    /**
     * Dernier message de chacune de ces conversations.
     *
     * <p>Une seule requête pour toute la page : résolu conversation par conversation, le
     * champ {@code lastMessage} en ajouterait une par ligne (R6).
     */
    @Query("""
           select m from Message m
           where m.conversation.id in :conversationIds
             and m.status = :statut
             and m.createdAt = (select max(m2.createdAt) from Message m2
                                where m2.conversation.id = m.conversation.id
                                  and m2.status = :statut)
           """)
    List<Message> derniersDe(@Param("conversationIds") Collection<UUID> conversationIds,
                             @Param("statut") ContentStatus statut);

    /**
     * Les non-lus de plusieurs conversations, <strong>groupés</strong> : une requête pour
     * toute une page (R44), là où la liste en faisait une par conversation.
     *
     * <p>Chaque message est comparé à la dernière lecture <em>de sa propre</em>
     * conversation, par la jointure sur ma part. Le test de nullité porte sur une colonne,
     * pas sur un paramètre : PostgreSQL sait le typer (contrairement au piège R29).
     *
     * @return des paires [identifiant de conversation, nombre de non-lus] ; une
     *         conversation sans non-lu n'y figure pas
     */
    @Query("""
           select m.conversation.id, count(m) from Message m, ConversationMember cm
           where cm.id.conversationId = m.conversation.id
             and cm.id.userId = :moi
             and m.conversation.id in :conversationIds
             and m.status = :statut
             and m.sender.id <> :moi
             and (cm.lastReadAt is null or m.createdAt > cm.lastReadAt)
           group by m.conversation.id
           """)
    List<Object[]> compterNonLusPar(@Param("conversationIds") Collection<UUID> conversationIds,
                                    @Param("statut") ContentStatus statut,
                                    @Param("moi") UUID moi);

}
