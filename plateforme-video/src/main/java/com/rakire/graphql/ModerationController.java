package com.rakire.graphql;

import com.rakire.domain.enums.ModerationAction;
import com.rakire.domain.enums.ReportReason;
import com.rakire.domain.enums.TargetType;
import com.rakire.domain.moderation.ModerationResult;
import com.rakire.domain.moderation.Report;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.service.ModerationService;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Controller;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Signalements et file de modération.
 *
 * <p>Signaler est ouvert à tout compte — c'est la condition pour que chaque contenu puisse
 * l'être (règle 4.6). Lire la file et trancher sont réservés aux modérateurs.
 *
 * <p>Le type GraphQL {@code Report} n'expose <strong>jamais</strong> l'auteur du
 * signalement. Il est conservé en base pour l'enquête, mais le révéler exposerait à des
 * représailles qui décourageraient tout signalement.
 */
@Controller
public class ModerationController {

    private static final int MAX_PAGE = 50;

    private final ModerationService moderation;

    public ModerationController(ModerationService moderation) {
        this.moderation = moderation;
    }

    public record ReportPage(List<Report> items, String nextCursor, boolean hasMore) {}

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public boolean reportContent(@Argument TargetType targetType, @Argument UUID targetId,
                                 @Argument ReportReason reason, @Argument String details,
                                 @AuthenticationPrincipal Jwt jwt) {
        return moderation.signaler(moi(jwt), targetType, targetId, reason, details);
    }

    @QueryMapping
    @PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
    public ReportPage reportsQueue(@Argument Integer first, @Argument String after) {
        ModerationService.QueueCursor curseur = null;
        if (after != null) {
            String[] parties = Cursors.decode(after, 3);
            curseur = new ModerationService.QueueCursor(Integer.parseInt(parties[0]),
                    Instant.parse(parties[1]), UUID.fromString(parties[2]));
        }
        ModerationService.Page page = moderation.file(curseur, taille(first));
        return new ReportPage(page.items(), page.nextCursor(), page.hasMore());
    }

    @MutationMapping
    @PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
    public Report resolveReport(@Argument UUID id, @Argument ModerationAction action,
                                @Argument String note, @AuthenticationPrincipal Jwt jwt) {
        return moderation.resoudre(moi(jwt), id, action, note);
    }

    /** Nombre de signalements sur la même cible : un contenu signalé vingt fois se voit. */
    @SchemaMapping(typeName = "Report", field = "reportCount")
    public int reportCount(Report report) {
        return (int) Math.min(Integer.MAX_VALUE, moderation.signalementsSurLaCible(report));
    }

    /**
     * Un signalement sans auteur vient de l'analyse à la publication (R42). L'auteur d'un
     * signalement humain, lui, n'est jamais exposé : seul ce booléen l'est.
     */
    @SchemaMapping(typeName = "Report", field = "automatic")
    public boolean automatic(Report report) {
        return report.getReporterId() == null;
    }

    /** Avis des analyseurs automatiques, à titre indicatif : ils ne décident de rien. */
    @SchemaMapping(typeName = "Report", field = "autoModeration")
    public List<ModerationResult> autoModeration(Report report) {
        return moderation.analysesDe(report);
    }

    private static int taille(Integer first) {
        if (first == null) {
            return 20;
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
