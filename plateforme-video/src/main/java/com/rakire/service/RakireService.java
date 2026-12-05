package com.rakire.service;

import com.rakire.domain.enums.DuelStatus;
import com.rakire.domain.enums.NotificationType;
import com.rakire.domain.enums.TargetType;
import com.rakire.domain.enums.UserStatus;
import com.rakire.domain.enums.VideoStatus;
import com.rakire.domain.enums.VideoVisibility;
import com.rakire.domain.rakire.RakireAlliance;
import com.rakire.domain.rakire.RakireDuel;
import com.rakire.domain.rakire.RakireVote;
import com.rakire.domain.rakire.RakireVoteId;
import com.rakire.domain.user.User;
import com.rakire.domain.video.Video;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.RakireAllianceRepository;
import com.rakire.repository.RakireDuelRepository;
import com.rakire.repository.RakireVoteRepository;
import com.rakire.repository.UserBlockRepository;
import com.rakire.repository.UserRepository;
import com.rakire.repository.VideoRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Duels rakiré : défi, consentement, vote, clôture.
 *
 * <p><strong>Règle 4.1, non négociable.</strong> Un duel n'existe que si les deux parties
 * l'acceptent, et il référence une <strong>alliance</strong> — jamais l'appartenance de qui
 * que ce soit. Aucune méthode de cette classe ne lit ni n'écrit d'appartenance : le défieur
 * choisit l'alliance sous laquelle il place la taquinerie, et l'adversaire accepte ou non
 * ce cadre. C'est cet accord, et lui seul, qui distingue la rakiré du contenu offensant.
 */
@Service
public class RakireService {

    private final RakireDuelRepository duels;
    private final RakireAllianceRepository alliances;
    private final RakireVoteRepository votes;
    private final VideoRepository videos;
    private final UserRepository users;
    private final UserBlockRepository blocks;
    private final NotificationService notifications;
    private final DuelScorePublisher scores;
    private final RakireProperties properties;
    private final Clock clock;

    public RakireService(RakireDuelRepository duels, RakireAllianceRepository alliances,
                         RakireVoteRepository votes, VideoRepository videos,
                         UserRepository users, UserBlockRepository blocks,
                         NotificationService notifications, DuelScorePublisher scores,
                         RakireProperties properties, Clock clock) {
        this.duels = duels;
        this.alliances = alliances;
        this.votes = votes;
        this.videos = videos;
        this.users = users;
        this.blocks = blocks;
        this.notifications = notifications;
        this.scores = scores;
        this.properties = properties;
        this.clock = clock;
    }

    public record Page(List<RakireDuel> items, String nextCursor, boolean hasMore) {}

    /** Position dans la liste des duels en cours : fin du vote et identifiant. */
    public record DuelCursor(Instant votingEndsAt, UUID id) {}

    @Transactional(readOnly = true)
    public List<RakireAlliance> alliancesReconnues() {
        return alliances.findActiveWithGroups();
    }

    /**
     * Un duel, s'il est visible.
     *
     * <p>Un duel masqué — parce que l'alliance qui l'encadrait a été suspendue — n'est plus
     * lisible publiquement. La ligne demeure pour permettre un réexamen, mais la montrer
     * reviendrait à laisser circuler ce que la suspension retire.
     */
    @Transactional(readOnly = true)
    public RakireDuel parId(UUID duelId) {
        return duels.findById(duelId).filter(d -> d.getHiddenAt() == null).orElse(null);
    }

    @Transactional(readOnly = true)
    public List<RakireDuel> mesInvitations(UUID moi) {
        return duels.findByOpponentIdAndStatusOrderByCreatedAtDesc(moi, DuelStatus.PENDING);
    }

    @Transactional(readOnly = true)
    public Page duelsEnCours(DuelCursor curseur, int taille) {
        PageRequest page = PageRequest.of(0, taille + 1);
        List<RakireDuel> trouves = curseur == null
                ? duels.activeFirst(DuelStatus.ACTIVE, page)
                : duels.activeAfter(DuelStatus.ACTIVE, curseur.votingEndsAt(), curseur.id(), page);

        boolean encore = trouves.size() > taille;
        List<RakireDuel> items = encore ? trouves.subList(0, taille) : trouves;
        if (items.isEmpty()) {
            return new Page(List.of(), null, false);
        }
        RakireDuel dernier = items.get(items.size() - 1);
        String suivant = encore
                ? com.rakire.graphql.Cursors.encode(dernier.getVotingEndsAt(), dernier.getId())
                : null;
        return new Page(List.copyOf(items), suivant, encore);
    }

    /**
     * Lance un défi. Le duel naît en attente : il n'existe pas encore.
     *
     * <p>Un seul défi en attente à la fois vers la même personne. Sans cette limite, défier
     * quelqu'un en boucle remplirait ses invitations, et l'exigence de consentement se
     * retournerait en moyen de harcèlement.
     */
    @Transactional
    public RakireDuel defier(UUID moi, UUID adversaireId, Integer allianceId, UUID videoDeDefiId) {
        if (moi.equals(adversaireId)) {
            throw new ApiException(ErrorCode.SELF_ACTION, "On ne se défie pas soi-même");
        }

        User adversaire = users.findById(adversaireId)
                .filter(u -> u.getStatus() == UserStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Ce compte est introuvable"));

        if (!blocks.findBlockedEitherWayAmong(moi, List.of(adversaireId)).isEmpty()) {
            throw new ApiException(ErrorCode.USER_BLOCKED, "Ce défi n'est pas possible");
        }
        if (duels.existsByChallengerIdAndOpponentIdAndStatus(moi, adversaireId, DuelStatus.PENDING)) {
            throw new ApiException(ErrorCode.DUEL_ALREADY_PENDING,
                    "Vous avez déjà un défi en attente auprès de cette personne");
        }

        RakireAlliance alliance = alliances.findById(allianceId)
                .filter(RakireAlliance::isActive)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND,
                        "Cette alliance n'est pas reconnue"));

        User defieur = users.findById(moi)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Ce compte est introuvable"));

        Instant maintenant = Instant.now(clock);
        RakireDuel duel = new RakireDuel();
        duel.setAlliance(alliance);
        duel.setChallenger(defieur);
        duel.setOpponent(adversaire);
        duel.setChallengeVideo(maVideoPublique(moi, videoDeDefiId));
        duel.setExpiresAt(maintenant.plus(properties.invitationTtl()));
        RakireDuel enregistre = duels.save(duel);

        notifications.notifier(adversaireId, moi, NotificationType.DUEL_INVITE,
                TargetType.DUEL, enregistre.getId(), null);
        return enregistre;
    }

    /**
     * Accepte le défi : c'est à cet instant que le duel existe.
     *
     * <p>Seul l'adversaire désigné peut accepter, et il doit fournir sa propre vidéo de
     * réponse — le consentement se matérialise par un acte, pas par un simple bouton.
     */
    @Transactional
    public RakireDuel accepter(UUID moi, UUID duelId, UUID videoDeReponseId) {
        RakireDuel duel = monInvitation(moi, duelId);
        duel.setResponseVideo(maVideoPublique(moi, videoDeReponseId));

        try {
            duel.accept(Instant.now(clock), properties.votingDuration());
        } catch (IllegalStateException e) {
            throw new ApiException(ErrorCode.DUEL_INVITATION_CLOSED, "Cette invitation n'est plus valable");
        }

        notifications.notifier(duel.getChallenger().getId(), moi, NotificationType.DUEL_ACCEPTED,
                TargetType.DUEL, duelId, null);
        return duel;
    }

    /** Refuse le défi. Le refus est définitif : on ne revient pas sur un consentement donné. */
    @Transactional
    public RakireDuel refuser(UUID moi, UUID duelId) {
        RakireDuel duel = monInvitation(moi, duelId);
        try {
            duel.decline();
        } catch (IllegalStateException e) {
            throw new ApiException(ErrorCode.DUEL_INVITATION_CLOSED, "Cette invitation n'est plus valable");
        }
        return duel;
    }

    /**
     * Vote pour l'un des deux participants.
     *
     * <p>Un seul vote par personne, garanti par la clé primaire {@code (duel, votant)} :
     * l'unicité est tenue par la base et non par une lecture préalable, qui laisserait
     * passer deux votes simultanés.
     *
     * <p>Les participants ne votent pas — un duel ne se gagne pas en votant pour soi.
     */
    @Transactional
    public RakireDuel voter(UUID moi, UUID duelId, UUID pourQui) {
        RakireDuel duel = duels.findById(duelId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Ce duel est introuvable"));

        // Un duel masqué ferme son vote : laisser voter sur ce que plus personne ne voit
        // donnerait un résultat bâti sur les seuls votes antérieurs à la suspension.
        if (duel.getStatus() != DuelStatus.ACTIVE
                || duel.getHiddenAt() != null
                || Instant.now(clock).isAfter(duel.getVotingEndsAt())) {
            throw new ApiException(ErrorCode.DUEL_VOTING_CLOSED, "Le vote de ce duel est fermé");
        }

        UUID defieur = duel.getChallenger().getId();
        UUID adversaire = duel.getOpponent().getId();
        if (moi.equals(defieur) || moi.equals(adversaire)) {
            throw new ApiException(ErrorCode.SELF_ACTION, "Les participants ne votent pas");
        }
        if (!pourQui.equals(defieur) && !pourQui.equals(adversaire)) {
            throw new ApiException(ErrorCode.VALIDATION, "Ce vote ne désigne aucun participant");
        }
        if (votes.existsById(new RakireVoteId(duelId, moi))) {
            throw new ApiException(ErrorCode.ALREADY_VOTED, "Vous avez déjà voté pour ce duel");
        }

        RakireVote vote = new RakireVote();
        vote.setId(new RakireVoteId(duelId, moi));
        vote.setVotedForId(pourQui);
        votes.save(vote);

        if (pourQui.equals(defieur)) {
            duels.incrementChallengerVotes(duelId);
        } else {
            duels.incrementOpponentVotes(duelId);
        }

        scores.publish(duelId);
        return duels.findById(duelId).orElseThrow();
    }

    /** Pour qui ce spectateur a-t-il voté, s'il a voté ? */
    @Transactional(readOnly = true)
    public UUID monVote(UUID moi, UUID duelId) {
        if (moi == null) {
            return null;
        }
        return votes.findById(new RakireVoteId(duelId, moi))
                .map(RakireVote::getVotedForId)
                .orElse(null);
    }

    /**
     * Clôture un duel dont le vote est terminé et prévient les deux participants.
     *
     * <p>En cas d'égalité il n'y a pas de gagnant, et c'est très bien ainsi : la rakiré est
     * un jeu de taquineries, pas un classement.
     */
    @Transactional
    public void cloturer(UUID duelId) {
        RakireDuel duel = duels.findById(duelId).orElse(null);
        // Un duel masqué ne se clôt pas : lui désigner un gagnant donnerait un résultat à
        // un affrontement que la plateforme a retiré.
        if (duel == null || duel.getStatus() != DuelStatus.ACTIVE || duel.getHiddenAt() != null) {
            return;
        }
        duel.finish();

        Map<String, Object> resultat = Map.of("extrait", resume(duel));
        notifications.notifier(duel.getChallenger().getId(), null, NotificationType.DUEL_RESULT,
                TargetType.DUEL, duelId, resultat);
        notifications.notifier(duel.getOpponent().getId(), null, NotificationType.DUEL_RESULT,
                TargetType.DUEL, duelId, resultat);
        scores.publish(duelId);
    }

    private static String resume(RakireDuel duel) {
        if (duel.getWinner() == null) {
            return "Votre duel se termine sur une égalité";
        }
        return "Votre duel est terminé : " + duel.getWinner().getUsername() + " l'emporte";
    }

    /** L'invitation existe, elle m'est adressée, et elle attend encore une réponse. */
    private RakireDuel monInvitation(UUID moi, UUID duelId) {
        return duels.findById(duelId)
                .filter(d -> d.getOpponent().getId().equals(moi))
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Ce duel est introuvable"));
    }

    /**
     * Vidéo m'appartenant, publiée et publique.
     *
     * <p>Un duel est public par nature : il est regardé et voté. Y engager une vidéo privée
     * la rendrait visible par ce biais.
     */
    private Video maVideoPublique(UUID moi, UUID videoId) {
        return videos.findById(videoId)
                .filter(v -> v.getAuthor().getId().equals(moi))
                .filter(v -> v.getStatus() == VideoStatus.PUBLISHED)
                .filter(v -> v.getVisibility() == VideoVisibility.PUBLIC)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND,
                        "Cette vidéo est introuvable ou n'est pas publique"));
    }
}
