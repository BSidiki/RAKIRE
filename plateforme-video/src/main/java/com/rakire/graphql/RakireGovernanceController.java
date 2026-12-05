package com.rakire.graphql;

import com.rakire.domain.enums.RakireGroupType;
import com.rakire.domain.rakire.AllianceEvent;
import com.rakire.domain.rakire.AllianceSuggestion;
import com.rakire.domain.rakire.RakireAlliance;
import com.rakire.domain.user.User;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.service.RakireGovernanceService;
import org.dataloader.DataLoader;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Controller;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Gouvernance du catalogue des alliances rakiré.
 *
 * <p>Proposer est ouvert à tout compte : le catalogue gagne à être nourri par ceux qui
 * connaissent leur région. Créer, activer et suspendre sont réservés aux modérateurs, et
 * aucun de ces chemins ne publie automatiquement quoi que ce soit.
 *
 * <p>Le type {@code AllianceSuggestion} <strong>n'expose jamais son auteur</strong>.
 * Rapprocher une personne de deux noms de groupes laisserait deviner ce que la règle 4.1
 * protège (R43).
 */
@Controller
public class RakireGovernanceController {

    private static final int MAX_PAGE = 50;

    private final RakireGovernanceService gouvernance;

    public RakireGovernanceController(RakireGovernanceService gouvernance) {
        this.gouvernance = gouvernance;
    }

    @QueryMapping
    @PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
    public List<RakireAlliance> allianceCatalog() {
        return gouvernance.catalogue();
    }

    @QueryMapping
    @PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
    public List<AllianceEvent> allianceHistory(@Argument Integer allianceId) {
        return gouvernance.journalDe(allianceId);
    }

    @QueryMapping
    @PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
    public List<AllianceSuggestion> allianceSuggestions(@Argument Integer first) {
        return gouvernance.fileDesPropositions(taille(first));
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public AllianceSuggestion proposeRakireAlliance(@Argument String groupAName,
                                                    @Argument String groupBName,
                                                    @Argument String description,
                                                    @Argument String sources,
                                                    @AuthenticationPrincipal Jwt jwt) {
        return gouvernance.proposer(moi(jwt), groupAName, groupBName, description, sources);
    }

    @MutationMapping
    @PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
    public AllianceSuggestion reviewAllianceSuggestion(@Argument UUID id, @Argument boolean accept,
                                                       @Argument String note,
                                                       @AuthenticationPrincipal Jwt jwt) {
        return gouvernance.statuer(moi(jwt), id, accept, note);
    }

    @MutationMapping
    @PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
    public RakireAlliance createRakireAlliance(@Argument String groupAName,
                                               @Argument RakireGroupType groupAType,
                                               @Argument String groupBName,
                                               @Argument RakireGroupType groupBType,
                                               @Argument String countryCode,
                                               @Argument String description,
                                               @Argument String sources,
                                               @Argument String forbiddenTopics,
                                               @AuthenticationPrincipal Jwt jwt) {
        return gouvernance.creerUneAlliance(moi(jwt), groupAName, groupAType, groupBName,
                groupBType, countryCode, description, sources, forbiddenTopics);
    }

    @MutationMapping
    @PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
    public RakireAlliance activateRakireAlliance(@Argument Integer id, @Argument String note,
                                                 @AuthenticationPrincipal Jwt jwt) {
        return gouvernance.activer(moi(jwt), id, note);
    }

    @MutationMapping
    @PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
    public RakireAlliance suspendRakireAlliance(@Argument Integer id, @Argument String reason,
                                                @AuthenticationPrincipal Jwt jwt) {
        return gouvernance.suspendre(moi(jwt), id, reason);
    }

    /** Le modérateur qui a pris la décision. Nul s'il a depuis quitté la plateforme. */
    @SchemaMapping(typeName = "AllianceEvent", field = "moderator")
    public CompletableFuture<User> moderator(AllianceEvent evenement,
                                             DataLoader<UUID, User> usersById) {
        return evenement.getActorId() == null
                ? CompletableFuture.completedFuture(null)
                : usersById.load(evenement.getActorId());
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
