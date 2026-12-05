package com.rakire.moderation;

import com.rakire.domain.enums.ContentStatus;
import com.rakire.domain.enums.ModerationDecision;
import com.rakire.domain.enums.ReportReason;
import com.rakire.domain.enums.ReportStatus;
import com.rakire.domain.enums.TargetType;
import com.rakire.domain.enums.VideoStatus;
import com.rakire.domain.enums.VideoVisibility;
import com.rakire.domain.moderation.Report;
import com.rakire.repository.CommentRepository;
import com.rakire.repository.ReportRepository;
import com.rakire.repository.SoundRepository;
import com.rakire.repository.VideoRepository;
import com.rakire.service.ModerationService;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Le pré-tri de la file, dans sa propre transaction.
 *
 * <p>Bean séparé de {@link ModerationScreeningJob} pour que le proxy Spring s'applique :
 * appelée depuis sa propre classe, la méthode n'aurait aucune transaction.
 *
 * <p><strong>Les messages privés ne sont jamais soumis.</strong> Les envoyer à un service
 * externe serait un transfert de conversations privées hors du Burkina, sans commune mesure
 * avec le gain espéré — un modérateur les lira s'il le faut, ce qui reste une intrusion
 * mais interne et tracée (R41). Seuls les contenus déjà publics sont analysés.
 *
 * <p>Ce que l'analyseur rend ne décide de rien : c'est un ordre de lecture proposé aux
 * modérateurs (règle 4.6).
 */
@Component
public class ModerationScreeningSteps {

    /** Par passage : borne les appels au fournisseur, le reste attend la fois suivante. */
    private static final int PAR_PASSAGE = 20;

    private final ReportRepository reports;
    private final ModerationService moderation;
    private final ContentModerator analyseur;
    private final VideoRepository videos;
    private final CommentRepository comments;
    private final SoundRepository sounds;
    private final ModerationProperties reglages;
    private final Clock clock;

    /** Fournisseurs consignés par l'analyse à la publication : un par passage. */
    static final String LEGENDE = "openai-publication";
    static final String TRANSCRIPTION = "openai-transcription";
    static final String COMMENTAIRE = "openai-publication";

    public ModerationScreeningSteps(ReportRepository reports, ModerationService moderation,
                                    ContentModerator analyseur, VideoRepository videos,
                                    CommentRepository comments, SoundRepository sounds,
                                    ModerationProperties reglages, Clock clock) {
        this.reports = reports;
        this.moderation = moderation;
        this.analyseur = analyseur;
        this.videos = videos;
        this.comments = comments;
        this.sounds = sounds;
        this.reglages = reglages;
        this.clock = clock;
    }

    /** @return le nombre de cibles effectivement analysées */
    @Transactional
    public int analyser() {
        List<Report> aAnalyser = reports.sansAnalyse(ReportStatus.PENDING,
                PageRequest.of(0, PAR_PASSAGE));

        int faits = 0;
        for (Report signalement : aAnalyser) {
            String texte = texteDe(signalement.getTargetType(), signalement.getTargetId());
            if (texte == null || texte.isBlank()) {
                continue;
            }
            var avis = analyseur.analyser(texte);
            if (avis.isPresent()) {
                moderation.consignerUneAnalyse(signalement.getTargetType(),
                        signalement.getTargetId(), "openai", avis.get().decision(),
                        avis.get().categorie());
                faits++;
            }
        }
        return faits;
    }

    /**
     * Analyse les contenus publics récents <strong>dès leur publication</strong> (R42), sans
     * attendre qu'on les signale.
     *
     * <p>Rien n'est fait pendant la publication elle-même : ni lenteur pour qui publie, ni
     * échec s'il faut appeler un fournisseur indisponible. Ce passage reprend, dans la
     * fenêtre de rattrapage, ce qui n'a pas encore été vu : commentaires, légendes, puis
     * transcriptions quand elles arrivent. Un fournisseur muet ne consigne rien, et le
     * contenu sera repris au passage suivant.
     *
     * <p>Un avis inquiétant crée un signalement <strong>automatique</strong> ; il ne bloque
     * rien (règle 4.6). Une taquinerie rakiré ressemble souvent à du harcèlement pour un
     * analyseur : c'est un humain, qui connaît les codes, qui tranche.
     *
     * @return le nombre de contenus effectivement analysés
     */
    @Transactional
    public int analyserLesPublications() {
        if (!reglages.screenOnPublish()) {
            return 0;
        }
        Instant depuis = Instant.now(clock).minus(reglages.window());
        int faits = 0;

        for (var c : comments.nonAnalysesDepuis(ContentStatus.VISIBLE, depuis,
                TargetType.COMMENT, PageRequest.of(0, reglages.commentsPerPass()))) {
            faits += examiner(TargetType.COMMENT, c.getId(), c.getContent(), COMMENTAIRE);
        }
        PageRequest parVideos = PageRequest.of(0, reglages.videosPerPass());
        for (var v : videos.legendesNonAnalysees(VideoStatus.PUBLISHED, VideoVisibility.PUBLIC,
                depuis, TargetType.VIDEO, LEGENDE, parVideos)) {
            faits += examiner(TargetType.VIDEO, v.getId(), v.getCaption(), LEGENDE);
        }
        for (var v : videos.transcriptionsNonAnalysees(VideoStatus.PUBLISHED,
                VideoVisibility.PUBLIC, depuis, TargetType.VIDEO, TRANSCRIPTION, parVideos)) {
            faits += examiner(TargetType.VIDEO, v.getId(), v.getTranscript(), TRANSCRIPTION);
        }
        return faits;
    }

    /** @return 1 si l'analyse a eu lieu, 0 si le fournisseur n'a rien rendu */
    private int examiner(TargetType type, UUID id, String texte, String fournisseur) {
        var avis = analyseur.analyser(texte);
        if (avis.isEmpty()) {
            return 0;
        }
        moderation.consignerUneAnalyse(type, id, fournisseur, avis.get().decision(),
                avis.get().categorie());
        if (avis.get().decision() != ModerationDecision.ALLOW) {
            moderation.signalerAutomatiquement(type, id, motifPour(avis.get().categorie()),
                    avis.get().categorie());
        }
        return 1;
    }

    /**
     * Le motif de signalement que suggère une catégorie de l'analyseur.
     *
     * <p>Un contenu sexuel impliquant des mineurs devient une mise en danger d'un enfant :
     * c'est ce qui le met en tête de la file. Les catégories inconnues tombent dans
     * « autre » plutôt que d'être ignorées.
     */
    static ReportReason motifPour(String categorie) {
        if (categorie == null) {
            return ReportReason.OTHER;
        }
        if (categorie.equals("sexual/minors")) return ReportReason.CHILD_SAFETY;
        if (categorie.startsWith("sexual")) return ReportReason.NUDITY;
        if (categorie.startsWith("harassment")) return ReportReason.HARASSMENT;
        if (categorie.startsWith("hate")) return ReportReason.HATE;
        if (categorie.startsWith("violence") || categorie.startsWith("self-harm")
                || categorie.equals("illicit/violent")) {
            return ReportReason.VIOLENCE;
        }
        return ReportReason.OTHER;
    }

    /**
     * Le texte soumis à l'analyse, ou {@code null} s'il n'y a rien à soumettre.
     *
     * <p>Une vidéo est représentée par sa légende et sa transcription : l'image elle-même
     * n'est pas analysée, faute d'un fournisseur capable de le faire depuis ce serveur.
     */
    private String texteDe(TargetType cibleType, UUID cibleId) {
        return switch (cibleType) {
            case VIDEO -> videos.findById(cibleId)
                    .map(v -> (v.getCaption() == null ? "" : v.getCaption() + "\n")
                            + (v.getTranscript() == null ? "" : v.getTranscript()))
                    .orElse(null);
            case COMMENT -> comments.findById(cibleId)
                    .map(com.rakire.domain.video.Comment::getContent)
                    .orElse(null);
            case SOUND -> sounds.findById(cibleId)
                    .map(com.rakire.domain.sound.Sound::getTitle)
                    .orElse(null);
            // MESSAGE, USER, LIVE, EVENT, DUEL : rien à soumettre, ou rien qui doive
            // sortir de la plateforme.
            default -> null;
        };
    }
}
