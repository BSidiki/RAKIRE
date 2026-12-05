package com.rakire.service;

import com.rakire.domain.enums.DuelStatus;
import com.rakire.domain.enums.LedgerKind;
import com.rakire.domain.enums.LiveStatus;
import com.rakire.domain.enums.NotificationType;
import com.rakire.domain.enums.TargetType;
import com.rakire.domain.enums.UserStatus;
import com.rakire.domain.enums.VideoStatus;
import com.rakire.domain.monetization.Gift;
import com.rakire.domain.monetization.GiftSend;
import com.rakire.domain.monetization.LedgerEntry;
import com.rakire.domain.monetization.Wallet;
import com.rakire.domain.user.User;
import com.rakire.repository.GiftRepository;
import com.rakire.repository.GiftSendRepository;
import com.rakire.repository.LedgerEntryRepository;
import com.rakire.repository.LiveStreamRepository;
import com.rakire.repository.RakireDuelRepository;
import com.rakire.repository.UserBlockRepository;
import com.rakire.repository.UserRepository;
import com.rakire.repository.VideoRepository;
import com.rakire.repository.WalletRepository;
import com.rakire.security.AuthProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;

import java.time.Clock;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

/**
 * Envoi de cadeaux virtuels.
 *
 * <p>Exemple de référence pour tout mouvement d'argent (règle 4.3) : verrou sur les
 * portefeuilles <strong>dans un ordre fixe par UUID</strong>, mise à jour des soldes et
 * écritures au grand livre, dans une seule transaction. L'ordre fixe est ce qui empêche
 * deux échanges croisés de s'attendre mutuellement sans fin.
 *
 * <p>Avant que l'argent ne bouge, tout est vérifié en base (R45) :
 * <ul>
 *   <li>les deux comptes sont <strong>actifs</strong> — le jeton d'un compte banni reste
 *       valide quinze minutes (règle 4.4) ;</li>
 *   <li>l'expéditeur a l'<strong>âge</strong> de dépenser ({@code app.auth.min-spending-age}) ;</li>
 *   <li>aucun des deux n'a <strong>bloqué</strong> l'autre : un cadeau est un message, et
 *       un blocage doit faire taire aussi celui-là ;</li>
 *   <li>le <strong>contexte</strong> désigne bien le destinataire : sa vidéo publiée, son
 *       direct en cours, un duel où il figure. Sans cela, on annoncerait un cadeau dans le
 *       direct de quelqu'un d'autre que celui qui le reçoit.</li>
 * </ul>
 */
@Service
public class GiftService {

    /** Au-delà, c'est une erreur de saisie plutôt qu'un geste : on refuse avant de débiter. */
    static final int QUANTITE_MAX = 100;

    private final UserRepository users;
    private final GiftRepository gifts;
    private final GiftSendRepository giftSends;
    private final WalletRepository wallets;
    private final LedgerEntryRepository ledger;
    private final UserBlockRepository blocks;
    private final VideoRepository videos;
    private final LiveStreamRepository lives;
    private final RakireDuelRepository duels;
    private final NotificationService notifications;
    private final AuthProperties auth;
    private final Clock clock;

    public GiftService(UserRepository users, GiftRepository gifts, GiftSendRepository giftSends,
                       WalletRepository wallets, LedgerEntryRepository ledger,
                       UserBlockRepository blocks, VideoRepository videos,
                       LiveStreamRepository lives, RakireDuelRepository duels,
                       NotificationService notifications, AuthProperties auth, Clock clock) {
        this.users = users;
        this.gifts = gifts;
        this.giftSends = giftSends;
        this.wallets = wallets;
        this.ledger = ledger;
        this.blocks = blocks;
        this.videos = videos;
        this.lives = lives;
        this.duels = duels;
        this.notifications = notifications;
        this.auth = auth;
        this.clock = clock;
    }

    @Transactional
    public GiftSend sendGift(UUID senderId, UUID receiverId, int giftId, int quantity,
                             UUID videoId, UUID liveId, UUID duelId) {
        if (senderId.equals(receiverId)) {
            throw new ApiException(ErrorCode.SELF_ACTION, "On ne s'offre pas de cadeau à soi-même");
        }
        if (quantity <= 0 || quantity > QUANTITE_MAX) {
            throw new ApiException(ErrorCode.VALIDATION,
                    "La quantité doit être comprise entre 1 et " + QUANTITE_MAX);
        }
        User sender = users.findById(senderId)
                .filter(u -> u.getStatus() == UserStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(ErrorCode.ACCOUNT_DISABLED,
                        "Ce compte ne peut pas offrir de cadeau"));
        if (age(sender) < auth.minSpendingAge()) {
            throw new ApiException(ErrorCode.AGE_RESTRICTED,
                    "Offrir des cadeaux est réservé aux personnes de "
                            + auth.minSpendingAge() + " ans ou plus");
        }
        User receiver = users.findById(receiverId)
                .filter(u -> u.getStatus() == UserStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Destinataire introuvable"));
        if (blocks.existsByIdBlockerIdAndIdBlockedId(senderId, receiverId)
                || blocks.existsByIdBlockerIdAndIdBlockedId(receiverId, senderId)) {
            throw new ApiException(ErrorCode.USER_BLOCKED, "Action impossible avec ce compte");
        }
        verifierLeContexte(receiverId, videoId, liveId, duelId);

        Gift gift = gifts.findById(giftId)
                .filter(Gift::isActive)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Cadeau indisponible"));

        GiftSend send = GiftSend.of(sender, receiver, gift, quantity);
        send.setVideoId(videoId);
        send.setLiveId(liveId);
        send.setDuelId(duelId);

        // Verrouillage toujours dans le même ordre (par UUID) pour éviter les interblocages
        boolean senderFirst = senderId.compareTo(receiverId) < 0;
        Wallet first = lock(senderFirst ? senderId : receiverId);
        Wallet second = lock(senderFirst ? receiverId : senderId);
        Wallet senderWallet = senderFirst ? first : second;
        Wallet receiverWallet = senderFirst ? second : first;

        // Le portefeuille refuse un débit qui passerait sous zéro ; on traduit ce refus en
        // erreur métier, que le client sait présenter (INSUFFICIENT_COINS).
        if (senderWallet.getCoinBalance() < send.getCoinsSpent()) {
            throw new ApiException(ErrorCode.INSUFFICIENT_COINS,
                    "Votre solde de pièces est insuffisant");
        }
        senderWallet.debitCoins(send.getCoinsSpent());
        receiverWallet.creditEarnings(send.getCreatorXof());

        giftSends.save(send);
        ledger.save(new LedgerEntry(senderId, LedgerKind.GIFT_SENT, -send.getCoinsSpent(), 0, send.getId()));
        ledger.save(new LedgerEntry(receiverId, LedgerKind.GIFT_RECEIVED, 0, send.getCreatorXof(), send.getId()));

        // Le destinataire l'apprend ; la notification part après validation, avec le reste.
        TargetType cibleType = duelId != null ? TargetType.DUEL
                : liveId != null ? TargetType.LIVE
                : videoId != null ? TargetType.VIDEO
                : TargetType.USER;
        UUID cibleId = duelId != null ? duelId
                : liveId != null ? liveId
                : videoId != null ? videoId
                : senderId;
        notifications.notifier(receiverId, senderId, NotificationType.GIFT, cibleType, cibleId,
                Map.of("gift", gift.getName(), "quantity", quantity));
        return send;
    }

    /** Le contexte, s'il est donné, doit désigner le destinataire. */
    private void verifierLeContexte(UUID receiverId, UUID videoId, UUID liveId, UUID duelId) {
        if (videoId != null && videos.findById(videoId)
                .filter(v -> v.getStatus() == VideoStatus.PUBLISHED)
                .filter(v -> v.getAuthor().getId().equals(receiverId))
                .isEmpty()) {
            throw contexteInvalide();
        }
        if (liveId != null && lives.findById(liveId)
                .filter(l -> l.getStatus() == LiveStatus.LIVE)
                .filter(l -> l.getHost().getId().equals(receiverId))
                .isEmpty()) {
            throw contexteInvalide();
        }
        if (duelId != null && duels.findById(duelId)
                .filter(d -> d.getStatus() == DuelStatus.ACTIVE || d.getStatus() == DuelStatus.FINISHED)
                .filter(d -> d.getChallenger().getId().equals(receiverId)
                        || d.getOpponent().getId().equals(receiverId))
                .isEmpty()) {
            throw contexteInvalide();
        }
    }

    private static ApiException contexteInvalide() {
        return new ApiException(ErrorCode.NOT_FOUND, "Ce contenu n'est plus disponible");
    }

    private int age(User user) {
        LocalDate naissance = user.getBirthDate();
        if (naissance == null) {
            return 0;   // âge inconnu : on refuse plutôt que de supposer
        }
        return Period.between(naissance, LocalDate.now(clock.withZone(ZoneOffset.UTC))).getYears();
    }

    private Wallet lock(UUID userId) {
        return wallets.findForUpdate(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Portefeuille introuvable"));
    }
}
