package com.rakire.graphql;

import com.rakire.domain.messaging.Message;
import com.rakire.domain.user.User;
import com.rakire.domain.video.Video;
import com.rakire.service.MessagingService;
import com.rakire.storage.ObjectStorage;
import com.rakire.storage.StorageProperties;
import org.dataloader.DataLoader;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Champs des types Conversation et Message.
 *
 * <p>Les relations d'un message sont paresseuses et {@code open-in-view} est désactivé :
 * chacune passe par un chargeur, sans quoi une page de trente messages ferait soixante
 * requêtes (R6).
 */
@Controller
public class MessagingFieldsController {

    private final ObjectStorage storage;
    private final StorageProperties properties;

    public MessagingFieldsController(ObjectStorage storage, StorageProperties properties) {
        this.storage = storage;
        this.properties = properties;
    }

    // ---------------------------------------------------------------- Conversation

    @SchemaMapping(typeName = "Conversation", field = "id")
    public UUID id(MessagingService.ConversationView vue) {
        return vue.conversation().getId();
    }

    @SchemaMapping(typeName = "Conversation", field = "otherUser")
    public CompletableFuture<User> otherUser(MessagingService.ConversationView vue,
                                             DataLoader<UUID, User> usersById) {
        return usersById.load(vue.otherUserId());
    }

    @SchemaMapping(typeName = "Conversation", field = "lastMessage")
    public Message lastMessage(MessagingService.ConversationView vue) {
        return vue.lastMessage();
    }

    @SchemaMapping(typeName = "Conversation", field = "unreadCount")
    public int unreadCount(MessagingService.ConversationView vue) {
        return (int) Math.min(Integer.MAX_VALUE, vue.unreadCount());
    }

    @SchemaMapping(typeName = "Conversation", field = "muted")
    public boolean muted(MessagingService.ConversationView vue) {
        return vue.muted();
    }

    @SchemaMapping(typeName = "Conversation", field = "lastMessageAt")
    public java.time.Instant lastMessageAt(MessagingService.ConversationView vue) {
        return vue.conversation().getLastMessageAt();
    }

    // ---------------------------------------------------------------- Message

    @SchemaMapping(typeName = "Message", field = "conversationId")
    public UUID conversationId(Message message) {
        return message.getConversation().getId();
    }

    @SchemaMapping(typeName = "Message", field = "sender")
    public CompletableFuture<User> sender(Message message, DataLoader<UUID, User> usersById) {
        return usersById.load(message.getSender().getId());
    }

    @SchemaMapping(typeName = "Message", field = "sharedVideo")
    public CompletableFuture<Video> sharedVideo(Message message,
                                                DataLoader<UUID, Video> videosById) {
        return message.getSharedVideo() == null
                ? CompletableFuture.completedFuture(null)
                : videosById.load(message.getSharedVideo().getId());
    }

    /**
     * URL du média joint, signée à la demande.
     *
     * <p>Une image ou un message vocal envoyé en privé <strong>reste dans le bucket privé</strong> :
     * le construire avec l'adresse publique du CDN, comme on le faisait, donnait une URL soit
     * morte, soit ouverte à qui la devine — dans les deux cas un contenu privé confié à un
     * secret d'URL (R32).
     *
     * <p>La signature est refaite à chaque lecture et expire avec {@code app.storage.playback-ttl},
     * ce qui la rend révocable : un lien transmis à un tiers cesse de fonctionner, contrairement
     * à une URL publique partagée une fois pour toutes. Le droit d'accès, lui, est déjà vérifié
     * en amont — on n'obtient un {@code Message} qu'en étant membre de la conversation.
     */
    @SchemaMapping(typeName = "Message", field = "mediaUrl")
    public String mediaUrl(Message message) {
        String cle = message.getMediaKey();
        if (cle == null) {
            return null;
        }
        return storage.presignGet(properties.uploadsBucket(), cle, properties.playbackTtl())
                .toString();
    }
}
