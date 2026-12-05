package com.rakire.repository;

import com.rakire.domain.messaging.ConversationMember;
import com.rakire.domain.messaging.ConversationMemberId;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface ConversationMemberRepository
        extends JpaRepository<ConversationMember, ConversationMemberId> {

    /** Les deux participants d'une conversation. */
    List<ConversationMember> findByIdConversationId(UUID conversationId);

    /**
     * Les membres de plusieurs conversations à la fois : ma part (dernière lecture,
     * sourdine) et l'autre personne, pour toute une page en une requête (R44).
     */
    List<ConversationMember> findByIdConversationIdIn(Collection<UUID> conversationIds);

    /** Participations de cet utilisateur parmi ces conversations, pour le chargement par lots. */
    List<ConversationMember> findByIdUserIdAndIdConversationIdIn(UUID userId,
                                                                Collection<UUID> conversationIds);

    /**
     * Conversations de cet utilisateur, la plus récemment animée d'abord.
     *
     * <p>Une conversation sans aucun message n'a pas à figurer dans la liste : elle
     * n'existe pour l'utilisateur qu'à partir du premier message échangé.
     */
    @Query("""
           select m.id.conversationId from ConversationMember m
             join Conversation c on c.id = m.id.conversationId
           where m.id.userId = :moi
             and c.lastMessageAt is not null
           order by c.lastMessageAt desc, c.id desc
           """)
    List<UUID> mesConversationsFirst(@Param("moi") UUID moi, Pageable page);

    /** Page suivante. Curseur sur (dernier message, identifiant). */
    @Query("""
           select m.id.conversationId from ConversationMember m
             join Conversation c on c.id = m.id.conversationId
           where m.id.userId = :moi
             and c.lastMessageAt is not null
             and (c.lastMessageAt < :apresDate
                  or (c.lastMessageAt = :apresDate and c.id < :apresId))
           order by c.lastMessageAt desc, c.id desc
           """)
    List<UUID> mesConversationsAfter(@Param("moi") UUID moi,
                                     @Param("apresDate") Instant apresDate,
                                     @Param("apresId") UUID apresId,
                                     Pageable page);
}
