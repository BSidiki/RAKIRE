package com.rakire.service;

import com.rakire.domain.enums.ContentStatus;
import com.rakire.domain.enums.MessageKind;
import com.rakire.domain.enums.NotificationType;
import com.rakire.domain.enums.TargetType;
import com.rakire.domain.enums.UserStatus;
import com.rakire.domain.enums.VideoStatus;
import com.rakire.domain.enums.VideoVisibility;
import com.rakire.domain.messaging.Conversation;
import com.rakire.domain.messaging.ConversationMember;
import com.rakire.domain.messaging.ConversationMemberId;
import com.rakire.domain.messaging.Message;
import com.rakire.domain.user.User;
import com.rakire.domain.video.Video;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.ConversationMemberRepository;
import com.rakire.repository.ConversationRepository;
import com.rakire.repository.FollowRepository;
import com.rakire.repository.MessageRepository;
import com.rakire.repository.UserBlockRepository;
import com.rakire.repository.UserRepository;
import com.rakire.repository.VideoRepository;
import com.rakire.storage.UploadService;
import com.rakire.storage.UploadUsage;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Conversations privées : envoi, lecture, réglages. */
@Service
public class MessagingService {

    /** Longueur maximale d'un message, alignée sur la colonne. */
    private static final int CONTENU_MAX = 2000;

    private final ConversationRepository conversations;
    private final ConversationMemberRepository membres;
    private final MessageRepository messages;
    private final UserRepository users;
    private final FollowRepository follows;
    private final UserBlockRepository blocks;
    private final VideoRepository videos;
    private final UploadService uploads;
    private final MessagingPolicy policy;
    private final MessagePublisher publisher;
    private final NotificationService notifications;
    private final Clock clock;

    public MessagingService(ConversationRepository conversations,
                            ConversationMemberRepository membres,
                            MessageRepository messages, UserRepository users,
                            FollowRepository follows, UserBlockRepository blocks,
                            VideoRepository videos, UploadService uploads,
                            MessagingPolicy policy, MessagePublisher publisher,
                            NotificationService notifications, Clock clock) {
        this.conversations = conversations;
        this.membres = membres;
        this.messages = messages;
        this.users = users;
        this.follows = follows;
        this.blocks = blocks;
        this.videos = videos;
        this.uploads = uploads;
        this.policy = policy;
        this.publisher = publisher;
        this.notifications = notifications;
        this.clock = clock;
    }

    /** Une conversation vue par l'un de ses deux membres. */
    public record ConversationView(Conversation conversation, UUID otherUserId,
                                   Message lastMessage, long unreadCount, boolean muted) {}

    public record ConversationPage(List<ConversationView> items, String nextCursor, boolean hasMore) {}

    public record MessagePage(List<Message> items, String nextCursor, boolean hasMore) {}

    /**
     * Envoie un message, en créant la conversation au premier échange.
     *
     * <p>Le droit d'écrire est vérifié à <strong>chaque</strong> message et non seulement à
     * l'ouverture : un blocage, un changement de préférence ou un anniversaire peuvent
     * survenir entre deux messages d'une conversation déjà ouverte.
     */
    @Transactional
    public Message envoyer(UUID moi, UUID destinataireId, MessageKind kind, String contenu,
                           UUID videoPartageeId, String mediaKey) {
        if (moi.equals(destinataireId)) {
            throw new ApiException(ErrorCode.SELF_ACTION, "On ne s'écrit pas à soi-même");
        }

        User expediteur = actif(moi);
        User destinataire = actif(destinataireId);
        if (!policy.canMessage(expediteur, destinataire, relations(moi, destinataireId))) {
            throw new ApiException(ErrorCode.MESSAGING_NOT_ALLOWED,
                    "Vous ne pouvez pas écrire à cette personne");
        }

        Conversation conversation = conversationDe(moi, destinataireId);
        Instant maintenant = Instant.now(clock);

        Message message = new Message();
        message.setConversation(conversation);
        message.setSender(expediteur);
        message.setKind(kind == null ? MessageKind.TEXT : kind);
        remplirLeContenu(moi, message, contenu, videoPartageeId, mediaKey);
        Message enregistre = messages.save(message);

        conversation.setLastMessageAt(maintenant);

        // Diffusion après validation : une autre instance recharge la ligne en base pour
        // la distribuer et ne la trouverait pas encore autrement (R26).
        apresValidation(() -> publisher.publish(destinataireId, enregistre));
        notifications.notifier(destinataireId, moi, NotificationType.MESSAGE,
                TargetType.MESSAGE, enregistre.getId(), null);
        return enregistre;
    }

    @Transactional(readOnly = true)
    public ConversationPage mesConversations(UUID moi, Instant apresDate, UUID apresId, int taille) {
        PageRequest page = PageRequest.of(0, taille + 1);
        List<UUID> ids = apresDate == null
                ? membres.mesConversationsFirst(moi, page)
                : membres.mesConversationsAfter(moi, apresDate, apresId, page);

        boolean encore = ids.size() > taille;
        List<UUID> retenues = encore ? ids.subList(0, taille) : ids;
        if (retenues.isEmpty()) {
            return new ConversationPage(List.of(), null, false);
        }

        Map<UUID, Message> derniers = messages.derniersDe(retenues, ContentStatus.VISIBLE).stream()
                .collect(java.util.stream.Collectors.toMap(
                        m -> m.getConversation().getId(), m -> m, (a, b) -> a));

        // Tout par lots : une requête par nature d'information, jamais une par conversation.
        // La liste était la plus rouverte de l'application, et coûtait quatre requêtes par
        // ligne — quatre-vingts pour une page de vingt (R44).
        Map<UUID, Conversation> parId = conversations.findAllById(retenues).stream()
                .collect(java.util.stream.Collectors.toMap(Conversation::getId, c -> c));
        Map<UUID, ConversationMember> mesParts = new java.util.HashMap<>();
        Map<UUID, UUID> autres = new java.util.HashMap<>();
        for (ConversationMember m : membres.findByIdConversationIdIn(retenues)) {
            UUID conversationId = m.getId().getConversationId();
            if (m.getId().getUserId().equals(moi)) {
                mesParts.put(conversationId, m);
            } else {
                autres.put(conversationId, m.getId().getUserId());
            }
        }
        Map<UUID, Long> nonLus = new java.util.HashMap<>();
        for (Object[] ligne : messages.compterNonLusPar(retenues, ContentStatus.VISIBLE, moi)) {
            nonLus.put((UUID) ligne[0], (Long) ligne[1]);
        }

        List<ConversationView> vues = new java.util.ArrayList<>(retenues.size());
        for (UUID conversationId : retenues) {
            Conversation conversation = parId.get(conversationId);
            ConversationMember maPart = mesParts.get(conversationId);
            UUID autre = autres.get(conversationId);
            if (conversation == null || maPart == null || autre == null) {
                // Conversation incomplète (un membre supprimé entre-temps) : on l'omet
                // plutôt que de faire échouer toute la liste.
                continue;
            }
            vues.add(new ConversationView(conversation, autre, derniers.get(conversationId),
                    nonLus.getOrDefault(conversationId, 0L), maPart.isMuted()));
        }
        if (vues.isEmpty()) {
            return new ConversationPage(List.of(), null, false);
        }

        Conversation derniere = vues.get(vues.size() - 1).conversation();
        String suivant = encore
                ? com.rakire.graphql.Cursors.encode(
                        derniere.getLastMessageAt(), derniere.getId())
                : null;
        return new ConversationPage(List.copyOf(vues), suivant, encore);
    }

    @Transactional(readOnly = true)
    public MessagePage messages(UUID moi, UUID conversationId, Instant apresDate,
                                UUID apresId, int taille) {
        maPart(moi, conversationId);   // vérifie l'appartenance avant toute lecture

        PageRequest page = PageRequest.of(0, taille + 1);
        List<Message> trouves = apresDate == null
                ? messages.pageFirst(conversationId, ContentStatus.VISIBLE, page)
                : messages.pageAfter(conversationId, ContentStatus.VISIBLE, apresDate, apresId, page);

        boolean encore = trouves.size() > taille;
        List<Message> items = encore ? trouves.subList(0, taille) : trouves;
        if (items.isEmpty()) {
            return new MessagePage(List.of(), null, false);
        }
        Message dernier = items.get(items.size() - 1);
        String suivant = encore
                ? com.rakire.graphql.Cursors.encode(dernier.getCreatedAt(), dernier.getId())
                : null;
        return new MessagePage(List.copyOf(items), suivant, encore);
    }

    @Transactional
    public boolean marquerLue(UUID moi, UUID conversationId) {
        maPart(moi, conversationId).setLastReadAt(Instant.now(clock));
        return true;
    }

    @Transactional
    public boolean mettreEnSourdine(UUID moi, UUID conversationId, boolean muted) {
        maPart(moi, conversationId).setMuted(muted);
        return true;
    }

    /** Flux des messages reçus par cet utilisateur. */
    public reactor.core.publisher.Flux<Message> flux(UUID moi) {
        return publisher.forRecipient(moi);
    }

    // ------------------------------------------------------------------

    /**
     * Remplit le message selon son type, et vérifie ce qui vient du client.
     *
     * <p>La clé du média est revérifiée auprès du stockage : elle doit appartenir à
     * l'expéditeur et correspondre à un fichier réellement présent (règle 4.5). Une vidéo
     * partagée doit être publique — partager un lien vers une vidéo privée la rendrait
     * lisible par ce détour.
     */
    private void remplirLeContenu(UUID moi, Message message, String contenu,
                                  UUID videoPartageeId, String mediaKey) {
        String texte = contenu == null ? null : contenu.trim();
        if (texte != null && texte.length() > CONTENU_MAX) {
            throw new ApiException(ErrorCode.VALIDATION,
                    "Un message ne peut pas dépasser " + CONTENU_MAX + " caractères");
        }
        message.setContent(texte == null || texte.isEmpty() ? null : texte);

        switch (message.getKind()) {
            case TEXT -> exigerDuTexte(message);
            case VIDEO_SHARE -> message.setSharedVideo(videoPubliquePartageable(videoPartageeId));
            case IMAGE, VOICE -> {
                if (mediaKey == null || mediaKey.isBlank()) {
                    throw new ApiException(ErrorCode.VALIDATION, "Ce message doit porter un média");
                }
                uploads.verifyOwnedObject(moi, UploadUsage.MESSAGE_MEDIA, mediaKey);
                message.setMediaKey(mediaKey);
            }
        }
    }

    private static void exigerDuTexte(Message message) {
        if (message.getContent() == null) {
            throw new ApiException(ErrorCode.VALIDATION, "Ce message est vide");
        }
    }

    private Video videoPubliquePartageable(UUID videoId) {
        if (videoId == null) {
            throw new ApiException(ErrorCode.VALIDATION, "Aucune vidéo à partager");
        }
        return videos.findById(videoId)
                .filter(v -> v.getStatus() == VideoStatus.PUBLISHED)
                .filter(v -> v.getVisibility() == VideoVisibility.PUBLIC)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND,
                        "Cette vidéo est introuvable ou n'est pas publique"));
    }

    /**
     * La conversation des deux personnes, créée au besoin.
     *
     * <p>Une clé de paire ordonnée, unique en base, garantit qu'il n'en existe qu'une : deux
     * premiers messages simultanés, un dans chaque sens, créeraient sinon deux conversations
     * parallèles que plus rien ne réunirait.
     */
    private Conversation conversationDe(UUID moi, UUID autre) {
        String cle = clePaire(moi, autre);
        return conversations.findByPairKey(cle).orElseGet(() -> creer(cle, moi, autre));
    }

    private Conversation creer(String cle, UUID moi, UUID autre) {
        Conversation conversation = new Conversation();
        conversation.setPairKey(cle);
        Conversation enregistree = conversations.save(conversation);
        membres.save(membre(enregistree.getId(), moi));
        membres.save(membre(enregistree.getId(), autre));
        return enregistree;
    }

    private static ConversationMember membre(UUID conversationId, UUID userId) {
        ConversationMember membre = new ConversationMember();
        membre.setId(new ConversationMemberId(conversationId, userId));
        return membre;
    }

    /** Identifiants triés : la paire (A,B) et la paire (B,A) donnent la même clé. */
    static String clePaire(UUID a, UUID b) {
        return a.toString().compareTo(b.toString()) < 0
                ? a + ":" + b
                : b + ":" + a;
    }

    private ConversationMember maPart(UUID moi, UUID conversationId) {
        return membres.findById(new ConversationMemberId(conversationId, moi))
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND,
                        "Cette conversation est introuvable"));
    }

    private UUID autreMembre(UUID moi, UUID conversationId) {
        return membres.findByIdConversationId(conversationId).stream()
                .map(m -> m.getId().getUserId())
                .filter(id -> !id.equals(moi))
                .findFirst()
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND,
                        "Cette conversation est incomplète"));
    }

    private User actif(UUID userId) {
        return users.findById(userId)
                .filter(u -> u.getStatus() == UserStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Ce compte est introuvable"));
    }

    private UserRelations relations(UUID moi, UUID autre) {
        List<UUID> cible = List.of(autre);
        return new UserRelations(
                !follows.findFolloweesAmong(moi, cible).isEmpty(),
                !follows.findFollowersAmong(moi, cible).isEmpty(),
                !blocks.findBlockedEitherWayAmong(moi, cible).isEmpty());
    }

    private static void apresValidation(Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            action.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }
}
