package com.rakire.service;

import com.rakire.domain.enums.ContentStatus;
import com.rakire.domain.enums.LiveStatus;
import com.rakire.domain.enums.ModerationAction;
import com.rakire.domain.enums.ModerationDecision;
import com.rakire.domain.enums.ReportReason;
import com.rakire.domain.enums.ReportStatus;
import com.rakire.domain.enums.TargetType;
import com.rakire.domain.enums.UserStatus;
import com.rakire.domain.enums.VideoStatus;
import com.rakire.domain.moderation.ModerationResult;
import com.rakire.domain.moderation.Report;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.CommentRepository;
import com.rakire.repository.LiveStreamRepository;
import com.rakire.repository.MessageRepository;
import com.rakire.repository.ModerationResultRepository;
import com.rakire.repository.ReportRepository;
import com.rakire.repository.SoundRepository;
import com.rakire.repository.UserRepository;
import com.rakire.repository.VideoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Signalements et décisions de modération.
 *
 * <p><strong>Règle 4.6 : l'IA assiste, un humain tranche.</strong> Rien dans cette classe
 * ne supprime de contenu automatiquement. L'analyse automatique ne fait que renseigner la
 * file d'attente ; la décision et son auteur sont toujours consignés.
 *
 * <p>C'est particulièrement vrai de la rakiré : une taquinerie rituelle entre alliances
 * reconnues ressemble, pour un classificateur généraliste, à du harcèlement. Seuls des
 * modérateurs qui en connaissent les codes peuvent faire la différence.
 */
@Service
public class ModerationService {

    private static final Logger log = LoggerFactory.getLogger(ModerationService.class);

    private static final int DETAILS_MAX = 500;

    private final ReportRepository reports;
    private final ModerationResultRepository resultats;
    private final VideoRepository videos;
    private final CommentRepository comments;
    private final MessageRepository messages;
    private final SoundRepository sounds;
    private final LiveStreamRepository lives;
    private final ModeratorGuard garde;
    private final UserRepository users;
    private final Clock clock;

    public ModerationService(ReportRepository reports, ModerationResultRepository resultats,
                             VideoRepository videos, CommentRepository comments,
                             MessageRepository messages, SoundRepository sounds,
                             LiveStreamRepository lives, UserRepository users,
                             ModeratorGuard garde, Clock clock) {
        this.reports = reports;
        this.resultats = resultats;
        this.videos = videos;
        this.comments = comments;
        this.messages = messages;
        this.sounds = sounds;
        this.lives = lives;
        this.users = users;
        this.garde = garde;
        this.clock = clock;
    }

    /** Une page de la file, avec le curseur de la suivante. */
    public record Page(List<Report> items, String nextCursor, boolean hasMore) {}

    /** Position dans la file : le rang de priorité, la date et l'identifiant. */
    public record QueueCursor(int rang, Instant date, UUID id) {}

    /**
     * Signale un contenu.
     *
     * <p>Renvoie toujours vrai, même si le signalement existait déjà : dire à quelqu'un
     * qu'il a déjà signalé ce contenu ne lui apprend rien d'utile, et laisser entendre que
     * son signalement a été ignoré le découragerait.
     *
     * <p><strong>L'auteur du signalement n'est jamais exposé</strong> à la personne
     * signalée : il figure en base pour les besoins de l'enquête, mais aucun champ GraphQL
     * ne le rend.
     */
    @Transactional
    public boolean signaler(UUID moi, TargetType cibleType, UUID cibleId, ReportReason motif,
                            String details) {
        if (cibleType == null || cibleId == null || motif == null) {
            throw new ApiException(ErrorCode.VALIDATION, "Signalement incomplet");
        }
        String precisions = details == null ? null : details.trim();
        if (precisions != null && precisions.length() > DETAILS_MAX) {
            throw new ApiException(ErrorCode.VALIDATION,
                    "Les précisions ne peuvent pas dépasser " + DETAILS_MAX + " caractères");
        }
        if (reports.existsByReporterIdAndTargetTypeAndTargetIdAndStatus(
                moi, cibleType, cibleId, ReportStatus.PENDING)) {
            // Déjà signalé par cette personne : compter deux fois ferait du signalement
            // une arme pour faire remonter n'importe quoi en tête de file.
            return true;
        }

        Report signalement = new Report();
        signalement.setReporterId(moi);
        signalement.setTargetType(cibleType);
        signalement.setTargetId(cibleId);
        signalement.setReason(motif);
        signalement.setDetails(precisions == null || precisions.isEmpty() ? null : precisions);
        reports.save(signalement);
        return true;
    }

    @Transactional(readOnly = true)
    public Page file(QueueCursor curseur, int taille) {
        PageRequest page = PageRequest.of(0, taille + 1);
        List<Report> trouves = curseur == null
                ? reports.fileFirst(ReportStatus.PENDING, ReportReason.CHILD_SAFETY, page)
                : reports.fileAfter(ReportStatus.PENDING, ReportReason.CHILD_SAFETY,
                        curseur.rang(), curseur.date(), curseur.id(), page);

        boolean encore = trouves.size() > taille;
        List<Report> items = encore ? trouves.subList(0, taille) : trouves;
        if (items.isEmpty()) {
            return new Page(List.of(), null, false);
        }
        Report dernier = items.get(items.size() - 1);
        String suivant = encore
                ? com.rakire.graphql.Cursors.encode(rang(dernier),
                        dernier.getCreatedAt(), dernier.getId())
                : null;
        return new Page(List.copyOf(items), suivant, encore);
    }

    /** Nombre total de signalements reçus par la même cible. */
    @Transactional(readOnly = true)
    public long signalementsSurLaCible(Report signalement) {
        return reports.countByTargetTypeAndTargetId(
                signalement.getTargetType(), signalement.getTargetId());
    }

    @Transactional(readOnly = true)
    public List<ModerationResult> analysesDe(Report signalement) {
        return resultats.findByTargetTypeAndTargetIdOrderByCreatedAtDesc(
                signalement.getTargetType(), signalement.getTargetId());
    }

    /**
     * Tranche un signalement.
     *
     * <p>La décision est consignée avec son auteur, et une trace est écrite dans
     * {@code moderation_results} au nom du modérateur : l'historique doit permettre de
     * savoir plus tard qui a décidé quoi, et pas seulement ce qu'il en est résulté.
     *
     * <p>Les autres signalements visant la même cible sont clos du même coup : dix
     * personnes qui signalent la même vidéo ne demandent pas dix décisions.
     */
    @Transactional
    public Report resoudre(UUID moderateurId, UUID reportId, ModerationAction action, String note) {
        // Une sanction se décide avec les droits d'aujourd'hui, relus en base (règle 4.4).
        garde.exigerUnModerateurActif(moderateurId);

        // Suspendre ou bannir vise une personne : la décision se justifie, pour pouvoir être
        // relue si elle est contestée.
        if ((action == ModerationAction.SUSPEND_USER || action == ModerationAction.BAN_USER)
                && (note == null || note.isBlank())) {
            throw new ApiException(ErrorCode.VALIDATION,
                    "Une suspension ou un bannissement doit être motivé par une note");
        }

        Report signalement = reports.findById(reportId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Signalement introuvable"));

        if (signalement.getStatus() != ReportStatus.PENDING) {
            throw new ApiException(ErrorCode.VALIDATION, "Ce signalement a déjà été traité");
        }

        appliquer(signalement, action);

        Instant maintenant = Instant.now(clock);
        signalement.setStatus(action == ModerationAction.NO_ACTION
                ? ReportStatus.REVIEWED_NO_ACTION
                : ReportStatus.REVIEWED_ACTION);
        signalement.setReviewedBy(moderateurId);
        signalement.setReviewedAt(maintenant);

        consigner(signalement, "human", action == ModerationAction.NO_ACTION
                ? ModerationDecision.ALLOW
                : ModerationDecision.BLOCK, note);

        clore(signalement, moderateurId, maintenant);
        return signalement;
    }

    /**
     * Enregistre l'avis d'un analyseur automatique.
     *
     * <p>Jamais suivi d'effet : il renseigne la file, et rien d'autre (règle 4.6).
     */
    /**
     * Place dans la file un contenu que l'analyse à la publication juge inquiétant (R42).
     *
     * <p>C'est un signalement <strong>sans auteur</strong> : personne ne l'a fait, et le
     * modérateur le voit comme tel. Il ne bloque rien — le contenu reste en ligne jusqu'à
     * la décision d'un humain (règle 4.6). Un seul par cible tant qu'il attend.
     */
    @Transactional
    public void signalerAutomatiquement(TargetType cibleType, UUID cibleId, ReportReason motif,
                                        String categorie) {
        if (reports.existsByReporterIdIsNullAndTargetTypeAndTargetIdAndStatus(
                cibleType, cibleId, ReportStatus.PENDING)) {
            return;
        }
        Report signalement = new Report();
        signalement.setTargetType(cibleType);
        signalement.setTargetId(cibleId);
        signalement.setReason(motif);
        signalement.setDetails(categorie == null
                ? "Détecté automatiquement"
                : "Détecté automatiquement (" + categorie + ")");
        reports.save(signalement);
    }

    @Transactional
    public void consignerUneAnalyse(TargetType cibleType, UUID cibleId, String fournisseur,
                                    ModerationDecision decision, String details) {
        ModerationResult resultat = new ModerationResult();
        resultat.setTargetType(cibleType);
        resultat.setTargetId(cibleId);
        resultat.setProvider(fournisseur);
        resultat.setDecision(decision);
        if (details != null) {
            resultat.setScores(java.util.Map.of("details", details));
        }
        resultats.save(resultat);
    }

    // ------------------------------------------------------------------

    /**
     * Applique la décision au contenu ou au compte visé.
     *
     * <p>Rien n'est effacé : un contenu est masqué ou retiré, jamais supprimé. Les
     * signalements y font référence, et une décision contestée doit pouvoir être réexaminée
     * sur pièces.
     */
    private void appliquer(Report signalement, ModerationAction action) {
        UUID cible = signalement.getTargetId();
        switch (action) {
            case NO_ACTION -> { }
            case HIDE_CONTENT -> masquer(signalement.getTargetType(), cible, ContentStatus.HIDDEN);
            case REMOVE_CONTENT -> masquer(signalement.getTargetType(), cible, ContentStatus.REMOVED);
            case SUSPEND_USER -> changerLeCompte(signalement, UserStatus.SUSPENDED);
            case BAN_USER -> changerLeCompte(signalement, UserStatus.BANNED);
            case TERMINATE_LIVE -> couperLeDirect(cible);
        }
    }

    private void masquer(TargetType cibleType, UUID cibleId, ContentStatus statut) {
        switch (cibleType) {
            case VIDEO -> videos.findById(cibleId).ifPresent(video ->
                    video.setStatus(statut == ContentStatus.HIDDEN
                            ? VideoStatus.REJECTED
                            : VideoStatus.REMOVED));
            case COMMENT -> comments.findById(cibleId).ifPresent(c -> c.setStatus(statut));
            case MESSAGE -> messages.findById(cibleId).ifPresent(m -> m.setStatus(statut));
            case SOUND -> sounds.findById(cibleId).ifPresent(s -> s.setStatus(statut));
            case LIVE -> couperLeDirect(cibleId);
            default -> throw new ApiException(ErrorCode.VALIDATION,
                    "Cette action ne s'applique pas à ce type de contenu");
        }
    }

    /**
     * Sanctionne un compte.
     *
     * <p>Le compte visé est celui de la cible, pas forcément celui du signalement : on
     * sanctionne l'auteur d'une vidéo, pas la vidéo.
     */
    private void changerLeCompte(Report signalement, UserStatus statut) {
        UUID compteId = auteurDe(signalement.getTargetType(), signalement.getTargetId());
        if (compteId == null) {
            throw new ApiException(ErrorCode.VALIDATION,
                    "Impossible de rattacher ce contenu à un compte");
        }
        users.findById(compteId).ifPresent(compte -> {
            compte.setStatus(statut);
            log.info("Compte {} passé en {} par décision de modération", compteId, statut);
        });
    }

    /** Qui a produit ce contenu ? Nécessaire pour sanctionner une personne, pas un objet. */
    private UUID auteurDe(TargetType cibleType, UUID cibleId) {
        return switch (cibleType) {
            case USER -> cibleId;
            case VIDEO -> videos.findById(cibleId).map(v -> v.getAuthor().getId()).orElse(null);
            case COMMENT -> comments.findById(cibleId).map(c -> c.getUser().getId()).orElse(null);
            case MESSAGE -> messages.findById(cibleId).map(m -> m.getSender().getId()).orElse(null);
            case LIVE -> lives.findById(cibleId).map(l -> l.getHost().getId()).orElse(null);
            case SOUND -> sounds.findById(cibleId)
                    .map(s -> s.getOwner() == null ? null : s.getOwner().getId()).orElse(null);
            default -> null;
        };
    }

    private void couperLeDirect(UUID liveId) {
        lives.findById(liveId).ifPresent(live -> {
            live.setStatus(LiveStatus.TERMINATED);
            live.setEndedAt(Instant.now(clock));
        });
    }

    /**
     * Clôt les autres signalements visant la même cible.
     *
     * <p>Sans cela, un contenu signalé par vingt personnes occuperait vingt places dans la
     * file après avoir été tranché une fois.
     */
    private void clore(Report tranche, UUID moderateurId, Instant maintenant) {
        int autres = reports.cloreLesAutres(tranche.getTargetType(), tranche.getTargetId(),
                tranche.getStatus(), ReportStatus.PENDING, moderateurId, maintenant);
        if (autres > 0) {
            log.debug("{} autre(s) signalement(s) clos sur la même cible", autres);
        }
    }

    private void consigner(Report signalement, String fournisseur, ModerationDecision decision,
                           String note) {
        ModerationResult resultat = new ModerationResult();
        resultat.setTargetType(signalement.getTargetType());
        resultat.setTargetId(signalement.getTargetId());
        resultat.setProvider(fournisseur);
        resultat.setDecision(decision);
        if (note != null && !note.isBlank()) {
            resultat.setScores(java.util.Map.of("note", note));
        }
        resultats.save(resultat);
    }

    /** Rang de priorité : 0 pour la protection de l'enfance, 1 pour le reste. */
    static int rang(Report signalement) {
        return signalement.getReason() == ReportReason.CHILD_SAFETY ? 0 : 1;
    }
}
