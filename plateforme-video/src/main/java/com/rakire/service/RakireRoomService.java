package com.rakire.service;

import com.rakire.domain.enums.NotificationType;
import com.rakire.domain.enums.RakireRoomStatus;
import com.rakire.domain.enums.TargetType;
import com.rakire.domain.enums.UserStatus;
import com.rakire.domain.rakire.RakireAlliance;
import com.rakire.domain.rakire.RakireRoom;
import com.rakire.domain.user.User;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.graphql.Cursors;
import com.rakire.repository.RakireAllianceRepository;
import com.rakire.repository.RakireRoomRepository;
import com.rakire.repository.UserBlockRepository;
import com.rakire.repository.UserRepository;
import com.rakire.security.AuthProperties;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Salons rakiré : proposition, consentement, prise en charge par un modérateur, ouverture,
 * clôture, et jetons d'accès LiveKit.
 *
 * <p>Même esprit que les duels : un salon n'existe que si l'invité <strong>accepte</strong>,
 * le silence expire l'invitation, et une seule invitation en attente à la fois vers la même
 * personne. Il n'ouvre qu'avec un <strong>modérateur de la plateforme</strong> (règle 4.6).
 *
 * <p>R46 : ce service ne manipule jamais le camp de personne. Qui est de quel côté ne
 * regarde que le salon en cours, en mémoire.
 */
@Service
public class RakireRoomService {

    /** On ne programme pas un salon plus loin que cela : l'invité s'engage sur une date. */
    static final Duration HORIZON = Duration.ofDays(30);
    /** Au plus court, l'invité a ce temps pour répondre. */
    static final Duration REPONSE_MIN = Duration.ofMinutes(15);

    private static final List<RakireRoomStatus> A_VENIR_OU_EN_COURS =
            List.of(RakireRoomStatus.LIVE, RakireRoomStatus.ACCEPTED);

    public record Acces(String url, String jeton, LiveKitTokens.Role role) {}

    public record Page(List<RakireRoom> items, String nextCursor, boolean hasMore) {}

    private final RakireRoomRepository salons;
    private final RakireAllianceRepository alliances;
    private final UserRepository users;
    private final UserBlockRepository blocks;
    private final NotificationService notifications;
    private final ModeratorGuard garde;
    private final LiveKitTokens jetons;
    private final RakireRoomProperties properties;
    private final AuthProperties auth;
    private final Clock clock;

    public RakireRoomService(RakireRoomRepository salons, RakireAllianceRepository alliances,
                             UserRepository users, UserBlockRepository blocks,
                             NotificationService notifications, ModeratorGuard garde,
                             LiveKitTokens jetons, RakireRoomProperties properties,
                             AuthProperties auth, Clock clock) {
        this.salons = salons;
        this.alliances = alliances;
        this.users = users;
        this.blocks = blocks;
        this.notifications = notifications;
        this.garde = garde;
        this.jetons = jetons;
        this.properties = properties;
        this.auth = auth;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ consentement

    /**
     * Propose un salon à un autre hôte. Le salon naît en attente : il n'existe pas encore.
     *
     * @param horaire l'heure prévue ; {@code null} pour tout de suite
     */
    @Transactional
    public RakireRoom proposer(UUID moi, UUID inviteId, Integer allianceId, String titre, Instant horaire) {
        if (moi.equals(inviteId)) {
            throw new ApiException(ErrorCode.SELF_ACTION, "On ne s'invite pas soi-même");
        }
        Instant maintenant = Instant.now(clock);
        Instant prevu = horaire == null ? maintenant : horaire;
        if (prevu.isBefore(maintenant.minus(Duration.ofMinutes(5))) || prevu.isAfter(maintenant.plus(HORIZON))) {
            throw new ApiException(ErrorCode.VALIDATION, "L'horaire du salon doit être dans les 30 prochains jours");
        }

        User hote = hoteEligible(moi, true);
        User invite = hoteEligible(inviteId, false);
        if (!blocks.findBlockedEitherWayAmong(moi, List.of(inviteId)).isEmpty()) {
            throw new ApiException(ErrorCode.USER_BLOCKED, "Ce salon n'est pas possible");
        }
        if (salons.existsByProposerIdAndInviteeIdAndStatus(moi, inviteId, RakireRoomStatus.PROPOSED)) {
            throw new ApiException(ErrorCode.ROOM_ALREADY_PENDING,
                    "Vous avez déjà un salon en attente auprès de cette personne");
        }

        RakireRoom salon = new RakireRoom();
        salon.setAlliance(allianceActive(allianceId));
        salon.setProposer(hote);
        salon.setInvitee(invite);
        salon.setTitle(titreNettoye(titre));
        salon.setScheduledAt(prevu);
        // Répondre avant l'horaire, et dans le délai d'invitation — mais jamais en moins
        // d'un quart d'heure, sans quoi un salon « tout de suite » serait inacceptable.
        Instant limite = prevu.isBefore(maintenant.plus(properties.invitationTtl()))
                ? prevu : maintenant.plus(properties.invitationTtl());
        Instant auPlusTot = maintenant.plus(REPONSE_MIN);
        salon.setInvitationExpiresAt(limite.isBefore(auPlusTot) ? auPlusTot : limite);
        RakireRoom enregistre = salons.save(salon);

        notifications.notifier(inviteId, moi, NotificationType.ROOM_INVITE, TargetType.ROOM,
                enregistre.getId(), null);
        return enregistre;
    }

    /** L'invité accepte : c'est à cet instant que le salon existe. */
    @Transactional
    public RakireRoom accepter(UUID moi, UUID salonId) {
        RakireRoom salon = monInvitation(moi, salonId);
        hoteEligible(moi, true);
        if (!salon.getAlliance().isActive()) {
            throw new ApiException(ErrorCode.ROOM_INVITATION_CLOSED, "Cette invitation n'est plus valable");
        }
        try {
            salon.accept(Instant.now(clock));
        } catch (IllegalStateException e) {
            throw new ApiException(ErrorCode.ROOM_INVITATION_CLOSED, "Cette invitation n'est plus valable");
        }
        notifications.notifier(salon.getProposer().getId(), moi, NotificationType.ROOM_ACCEPTED,
                TargetType.ROOM, salonId, null);
        return salon;
    }

    /** Refuse. Définitif, et sans avoir à se justifier. */
    @Transactional
    public RakireRoom refuser(UUID moi, UUID salonId) {
        RakireRoom salon = monInvitation(moi, salonId);
        try {
            salon.decline();
        } catch (IllegalStateException e) {
            throw new ApiException(ErrorCode.ROOM_INVITATION_CLOSED, "Cette invitation n'est plus valable");
        }
        return salon;
    }

    /** Un hôte renonce avant l'ouverture. L'autre hôte, et le modérateur, sont prévenus. */
    @Transactional
    public RakireRoom annuler(UUID moi, UUID salonId) {
        RakireRoom salon = salons.findForUpdate(salonId)
                .filter(s -> s.estHote(moi))
                .orElseThrow(() -> introuvable());
        try {
            salon.cancel();
        } catch (IllegalStateException e) {
            throw new ApiException(ErrorCode.ROOM_NOT_OPEN, "Ce salon ne peut plus être annulé");
        }
        prevenir(salon, moi);
        return salon;
    }

    // ------------------------------------------------------------------ modération

    /** Un modérateur prend en charge un salon accepté. Un seul par salon. */
    @Transactional
    public RakireRoom prendreEnCharge(UUID moi, UUID salonId) {
        garde.exigerUnModerateurActif(moi);
        RakireRoom salon = salons.findForUpdate(salonId).orElseThrow(this::introuvable);
        User moderateur = users.findById(moi).orElseThrow(this::introuvable);
        try {
            salon.assignModerator(moderateur);
        } catch (IllegalStateException e) {
            throw new ApiException(ErrorCode.ROOM_ALREADY_MODERATED,
                    "Ce salon n'est plus disponible pour une prise en charge");
        }
        return salon;
    }

    /** Le modérateur du salon l'ouvre au public. */
    @Transactional
    public RakireRoom ouvrir(UUID moi, UUID salonId) {
        garde.exigerUnModerateurActif(moi);
        RakireRoom salon = salons.findForUpdate(salonId)
                .filter(s -> s.estModerateur(moi))
                .orElseThrow(this::introuvable);
        if (!salon.getAlliance().isActive()) {
            throw new ApiException(ErrorCode.ROOM_NOT_OPEN, "Ce salon ne peut pas ouvrir");
        }
        try {
            salon.open(Instant.now(clock));
        } catch (IllegalStateException e) {
            throw new ApiException(ErrorCode.ROOM_NOT_OPEN, "Ce salon ne peut pas ouvrir");
        }
        return salon;
    }

    /**
     * Clôt le salon. Son modérateur, ou n'importe quel modérateur de la plateforme : un
     * salon qui dérape doit pouvoir être arrêté par quiconque en a le rôle.
     */
    @Transactional
    public RakireRoom clore(UUID moi, UUID salonId) {
        garde.exigerUnModerateurActif(moi);
        RakireRoom salon = salons.findForUpdate(salonId).orElseThrow(this::introuvable);
        try {
            salon.close(Instant.now(clock));
        } catch (IllegalStateException e) {
            throw new ApiException(ErrorCode.ROOM_NOT_OPEN, "Ce salon n'est pas ouvert");
        }
        return salon;
    }

    /**
     * Retire les salons d'une alliance suspendue, avec effet immédiat (règle 4.1) : ceux en
     * préparation sont annulés, ceux en cours clos. Message neutre aux hôtes et au
     * modérateur — ni motif, ni nom de groupe.
     *
     * <p>Appelée dans la transaction de la suspension.
     *
     * @return le nombre de salons retirés
     */
    @Transactional
    public int retirerPourAlliance(Integer allianceId) {
        List<RakireRoom> concernes = salons.findByAllianceIdAndStatusIn(allianceId,
                List.of(RakireRoomStatus.PROPOSED, RakireRoomStatus.ACCEPTED, RakireRoomStatus.LIVE));
        Instant maintenant = Instant.now(clock);
        for (RakireRoom salon : concernes) {
            if (salon.getStatus() == RakireRoomStatus.LIVE) {
                salon.close(maintenant);
            } else {
                salon.cancel();
            }
            prevenir(salon, null);
        }
        return concernes.size();
    }

    // ------------------------------------------------------------------ accès

    /**
     * Un jeton pour entrer dans le salon, avec les droits du rôle.
     *
     * <ul>
     *   <li>hôtes et modérateur : dès l'ouverture des coulisses, avant l'horaire ;</li>
     *   <li>tout autre compte : seulement une fois le salon ouvert, en spectateur.</li>
     * </ul>
     */
    @Transactional(readOnly = true)
    public Acces rejoindre(UUID moi, UUID salonId) {
        if (!properties.livekitConfigure()) {
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE, "Les salons sont momentanément indisponibles");
        }
        User compte = users.findById(moi)
                .filter(u -> u.getStatus() == UserStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(ErrorCode.ACCOUNT_DISABLED, "Ce compte ne peut pas entrer"));
        RakireRoom salon = salons.findById(salonId).orElseThrow(this::introuvable);

        Instant maintenant = Instant.now(clock);
        boolean coulissesOuvertes = !maintenant.isBefore(salon.getScheduledAt().minus(properties.backstageBefore()));
        boolean preparation = salon.getStatus() == RakireRoomStatus.ACCEPTED && coulissesOuvertes;
        boolean ouvert = salon.getStatus() == RakireRoomStatus.LIVE;

        LiveKitTokens.Role role;
        if (salon.estHote(moi) && (preparation || ouvert)) {
            role = LiveKitTokens.Role.HOST;
        } else if (salon.estModerateur(moi) && (preparation || ouvert)) {
            role = LiveKitTokens.Role.MODERATOR;
        } else if (ouvert) {
            role = LiveKitTokens.Role.VIEWER;
        } else {
            throw new ApiException(ErrorCode.ROOM_NOT_OPEN, "Ce salon n'est pas encore ouvert");
        }
        String jeton = jetons.emettre(salon.livekitRoomName(), moi, compte.getUsername(), role);
        return new Acces(properties.livekitUrl(), jeton, role);
    }

    // ------------------------------------------------------------------ lectures

    @Transactional(readOnly = true)
    public RakireRoom parId(UUID salonId) {
        return salons.findById(salonId).orElse(null);
    }

    /** L'agenda public : en cours et à venir, par horaire. */
    @Transactional(readOnly = true)
    public Page agenda(Instant apresDate, UUID apresId, int taille) {
        PageRequest page = PageRequest.of(0, taille + 1);
        List<RakireRoom> trouves = apresDate == null
                ? salons.agendaFirst(A_VENIR_OU_EN_COURS, page)
                : salons.agendaAfter(A_VENIR_OU_EN_COURS, apresDate, apresId, page);
        return paginer(trouves, taille);
    }

    /** Mes salons : invitations, propositions, à venir et en cours, comme hôte ou modérateur. */
    @Transactional(readOnly = true)
    public List<RakireRoom> mesSalons(UUID moi) {
        return salons.mesSalons(moi, List.of(RakireRoomStatus.PROPOSED, RakireRoomStatus.ACCEPTED,
                RakireRoomStatus.LIVE));
    }

    /** La file des modérateurs : salons acceptés qui n'en ont pas encore. */
    @Transactional(readOnly = true)
    public List<RakireRoom> fileDesModerateurs(UUID moi, int taille) {
        garde.exigerUnModerateurActif(moi);
        return salons.sansModerateur(RakireRoomStatus.ACCEPTED, PageRequest.of(0, taille));
    }

    // ------------------------------------------------------------------ outils

    /**
     * Un hôte possible : compte actif, autorisé à diffuser, et majeur au sens des directs.
     *
     * <p>Pour l'invité, le refus ne dit pas pourquoi : révéler qu'une personne est mineure
     * ou suspendue serait une fuite.
     */
    private User hoteEligible(UUID userId, boolean moi) {
        User u = users.findById(userId)
                .filter(x -> x.getStatus() == UserStatus.ACTIVE)
                .orElseThrow(() -> moi
                        ? new ApiException(ErrorCode.ACCOUNT_DISABLED, "Ce compte ne peut pas animer de salon")
                        : new ApiException(ErrorCode.NOT_FOUND, "Ce compte est introuvable"));
        boolean eligible = u.isLiveEnabled() && age(u) >= auth.minLiveAge();
        if (!eligible) {
            throw moi
                    ? new ApiException(ErrorCode.FORBIDDEN, "Votre compte n'est pas autorisé à animer un salon")
                    : new ApiException(ErrorCode.FORBIDDEN, "Cette personne ne peut pas animer de salon");
        }
        return u;
    }

    private RakireAlliance allianceActive(Integer allianceId) {
        return alliances.findById(allianceId)
                .filter(RakireAlliance::isActive)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Cette alliance n'est pas reconnue"));
    }

    private RakireRoom monInvitation(UUID moi, UUID salonId) {
        return salons.findForUpdate(salonId)
                .filter(s -> s.getInvitee().getId().equals(moi))
                .orElseThrow(this::introuvable);
    }

    /** Message neutre à tous ceux du salon, sauf [auteur]. */
    private void prevenir(RakireRoom salon, UUID auteur) {
        List<UUID> concernes = new ArrayList<>(List.of(salon.getProposer().getId(), salon.getInvitee().getId()));
        if (salon.getModerator() != null) {
            concernes.add(salon.getModerator().getId());
        }
        for (UUID personne : concernes) {
            if (!personne.equals(auteur)) {
                notifications.notifier(personne, null, NotificationType.ROOM_WITHDRAWN,
                        TargetType.ROOM, salon.getId(), null);
            }
        }
    }

    private Page paginer(List<RakireRoom> trouves, int taille) {
        boolean encore = trouves.size() > taille;
        List<RakireRoom> items = encore ? trouves.subList(0, taille) : trouves;
        if (items.isEmpty()) {
            return new Page(List.of(), null, false);
        }
        RakireRoom dernier = items.get(items.size() - 1);
        String suivant = encore ? Cursors.encode(dernier.getScheduledAt(), dernier.getId()) : null;
        return new Page(List.copyOf(items), suivant, encore);
    }

    private ApiException introuvable() {
        return new ApiException(ErrorCode.NOT_FOUND, "Ce salon est introuvable");
    }

    private static String titreNettoye(String titre) {
        if (titre == null || titre.isBlank()) {
            return null;
        }
        String propre = titre.trim();
        return propre.length() <= 150 ? propre : propre.substring(0, 150);
    }

    private int age(User user) {
        LocalDate naissance = user.getBirthDate();
        if (naissance == null) {
            return 0;
        }
        return Period.between(naissance, LocalDate.now(clock.withZone(ZoneOffset.UTC))).getYears();
    }

}
