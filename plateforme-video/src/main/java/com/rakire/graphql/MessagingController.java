package com.rakire.graphql;

import com.rakire.domain.enums.MessageKind;
import com.rakire.domain.messaging.Message;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.service.MessagingService;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Controller;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Conversations privées. Tout y est réservé aux deux participants. */
@Controller
public class MessagingController {

    private static final int MAX_PAGE = 50;

    private final MessagingService messagerie;

    public MessagingController(MessagingService messagerie) {
        this.messagerie = messagerie;
    }

    public record ConversationPage(List<MessagingService.ConversationView> items,
                                   String nextCursor, boolean hasMore) {}

    public record MessagePage(List<Message> items, String nextCursor, boolean hasMore) {}

    /** Entrée de la mutation, telle que déclarée dans le schéma. */
    public record SendMessageInput(UUID recipientId, MessageKind kind, String content,
                                   UUID sharedVideoId, String mediaKey) {}

    @QueryMapping
    @PreAuthorize("isAuthenticated()")
    public ConversationPage conversations(@Argument Integer first, @Argument String after,
                                          @AuthenticationPrincipal Jwt jwt) {
        Curseur curseur = Curseur.lire(after);
        MessagingService.ConversationPage page = messagerie.mesConversations(
                moi(jwt), curseur.date(), curseur.id(), taille(first, 20));
        return new ConversationPage(page.items(), page.nextCursor(), page.hasMore());
    }

    @QueryMapping
    @PreAuthorize("isAuthenticated()")
    public MessagePage messages(@Argument UUID conversationId, @Argument Integer first,
                                @Argument String after, @AuthenticationPrincipal Jwt jwt) {
        Curseur curseur = Curseur.lire(after);
        MessagingService.MessagePage page = messagerie.messages(
                moi(jwt), conversationId, curseur.date(), curseur.id(), taille(first, 30));
        return new MessagePage(page.items(), page.nextCursor(), page.hasMore());
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public Message sendMessage(@Argument SendMessageInput input, @AuthenticationPrincipal Jwt jwt) {
        return messagerie.envoyer(moi(jwt), input.recipientId(), input.kind(),
                input.content(), input.sharedVideoId(), input.mediaKey());
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public boolean markConversationRead(@Argument UUID conversationId,
                                        @AuthenticationPrincipal Jwt jwt) {
        return messagerie.marquerLue(moi(jwt), conversationId);
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public boolean muteConversation(@Argument UUID conversationId, @Argument boolean muted,
                                    @AuthenticationPrincipal Jwt jwt) {
        return messagerie.mettreEnSourdine(moi(jwt), conversationId, muted);
    }

    private record Curseur(Instant date, UUID id) {
        static Curseur lire(String after) {
            if (after == null) {
                return new Curseur(null, null);
            }
            String[] parties = Cursors.decode(after, 2);
            return new Curseur(Instant.parse(parties[0]), UUID.fromString(parties[1]));
        }
    }

    private static int taille(Integer first, int defaut) {
        if (first == null) {
            return defaut;
        }
        if (first <= 0) {
            throw new ApiException(ErrorCode.VALIDATION, "Le nombre d'éléments demandé doit être positif");
        }
        return Math.min(first, MAX_PAGE);
    }

    private static UUID moi(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
