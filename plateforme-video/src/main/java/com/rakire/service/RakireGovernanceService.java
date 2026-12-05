package com.rakire.service;

import com.rakire.domain.enums.AllianceEventAction;
import com.rakire.domain.enums.DuelStatus;
import com.rakire.domain.enums.NotificationType;
import com.rakire.domain.enums.RakireGroupType;
import com.rakire.domain.enums.SuggestionStatus;
import com.rakire.domain.enums.TargetType;
import com.rakire.domain.rakire.AllianceEvent;
import com.rakire.domain.rakire.AllianceSuggestion;
import com.rakire.domain.rakire.RakireAlliance;
import com.rakire.domain.rakire.RakireDuel;
import com.rakire.domain.rakire.RakireGroup;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.AllianceEventRepository;
import com.rakire.repository.AllianceSuggestionRepository;
import com.rakire.repository.RakireAllianceRepository;
import com.rakire.repository.RakireDuelRepository;
import com.rakire.repository.RakireGroupRepository;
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
 * Gouvernance du catalogue des alliances rakiré.
 *
 * <p>Ce catalogue est une <strong>donnée culturelle</strong>, pas technique : qui entretient
 * une parenté à plaisanterie avec qui, et sous quels noms, relève de gens qui en connaissent
 * les codes (règle 4.6). Ce service ne décide de rien — il donne aux modérateurs de quoi
 * décider, et garde la trace de ce qu'ils décident.
 *
 * <p>Trois garde-fous s'y retrouvent partout :
 * <ul>
 *   <li>une alliance <strong>naît inactive</strong> et le reste jusqu'à validation ;</li>
 *   <li>une proposition de la communauté <strong>n'est jamais publiée automatiquement</strong> ;</li>
 *   <li>chaque décision est <strong>journalisée</strong> avec son auteur et son motif.</li>
 * </ul>
 *
 * <p>Et la règle qui prime sur tout : aucune appartenance n'est stockée sur un utilisateur.
 * Les groupes forment un catalogue de noms auquel personne n'est rattaché.
 */
@Service
public class RakireGovernanceService {

    private static final Logger log = LoggerFactory.getLogger(RakireGovernanceService.class);

    private static final int NOM_MAX = 60;
    private static final int DESCRIPTION_MAX = 300;

    private final RakireAllianceRepository alliances;
    private final RakireGroupRepository groupes;
    private final RakireDuelRepository duels;
    private final AllianceEventRepository journal;
    private final AllianceSuggestionRepository suggestions;
    private final ModeratorGuard garde;
    private final NotificationService notifications;
    private final RakireRoomService salons;
    private final Clock clock;

    public RakireGovernanceService(RakireAllianceRepository alliances,
                                   RakireGroupRepository groupes, RakireDuelRepository duels,
                                   AllianceEventRepository journal,
                                   AllianceSuggestionRepository suggestions,
                                   NotificationService notifications, ModeratorGuard garde,
                                   RakireRoomService salons, Clock clock) {
        this.alliances = alliances;
        this.groupes = groupes;
        this.duels = duels;
        this.journal = journal;
        this.suggestions = suggestions;
        this.notifications = notifications;
        this.garde = garde;
        this.salons = salons;
        this.clock = clock;
    }

    /**
     * Crée une alliance, <strong>inactive</strong>.
     *
     * <p>Jamais active d'emblée, même créée par un modérateur : la validation est un acte
     * distinct, qui engage le comité et laisse sa propre trace. Créer et valider d'un même
     * geste rendrait la relecture impossible.
     *
     * <p>Les groupes sont créés au besoin : le catalogue se construit en même temps que les
     * alliances qui l'utilisent.
     */
    @Transactional
    public RakireAlliance creerUneAlliance(UUID moderateurId, String groupeA, RakireGroupType typeA,
                                           String groupeB, RakireGroupType typeB, String pays,
                                           String description, String sources,
                                           String sujetsInterdits) {
        garde.exigerUnModerateurActif(moderateurId);
        RakireGroup a = groupeOuCreation(groupeA, typeA, pays);
        RakireGroup b = groupeOuCreation(groupeB, typeB, pays);
        if (a.getId().equals(b.getId())) {
            throw new ApiException(ErrorCode.VALIDATION,
                    "Une alliance lie deux groupes distincts");
        }

        // La base impose group_a_id < group_b_id : une alliance n'existe qu'une fois,
        // quel que soit l'ordre dans lequel on la déclare.
        boolean aDAbord = a.getId() < b.getId();
        RakireAlliance alliance = new RakireAlliance();
        alliance.setGroupA(aDAbord ? a : b);
        alliance.setGroupB(aDAbord ? b : a);
        alliance.setDescription(tronquer(description, DESCRIPTION_MAX));
        alliance.setSources(exiger(sources, "Les sources"));
        alliance.setForbiddenTopics(sujetsInterdits);
        alliance.setActive(false);

        RakireAlliance enregistree = alliances.save(alliance);
        consigner(enregistree.getId(), moderateurId, AllianceEventAction.CREATED, null);
        return enregistree;
    }

    /**
     * Active une alliance après validation du comité.
     *
     * <p>Exige des sources : une alliance sans provenance n'est qu'une affirmation, et
     * l'activer la donnerait pour établie.
     */
    @Transactional
    public RakireAlliance activer(UUID moderateurId, Integer allianceId, String motif) {
        garde.exigerUnModerateurActif(moderateurId);
        RakireAlliance alliance = alliance(allianceId);
        if (alliance.isActive()) {
            return alliance;   // idempotent
        }
        if (alliance.getSources() == null || alliance.getSources().isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION,
                    "Une alliance ne peut être activée sans ses sources");
        }

        alliance.setActive(true);
        alliance.setValidatedBy(moderateurId);
        alliance.setValidatedAt(Instant.now(clock));
        alliance.setSuspendedReason(null);
        consigner(allianceId, moderateurId, AllianceEventAction.ACTIVATED, motif);
        return alliance;
    }

    /**
     * Suspend une alliance, avec effet immédiat sur les duels qu'elle encadre.
     *
     * <p>Les duels en attente sont annulés : leur cadre a disparu, personne n'a encore
     * consenti. Les duels en cours sont <strong>masqués</strong> et leur vote fermé — les
     * annuler effacerait un échange déjà public, et laisser voter donnerait un résultat
     * bâti sur les seuls votes antérieurs à la suspension.
     *
     * <p>Les participants reçoivent un message <strong>neutre</strong> : un duel a été
     * retiré. Jamais pourquoi, jamais au nom de quel groupe — ce serait désigner des
     * personnes pour une décision qui porte sur un catalogue.
     */
    @Transactional
    public RakireAlliance suspendre(UUID moderateurId, Integer allianceId, String motif) {
        garde.exigerUnModerateurActif(moderateurId);
        String raison = exiger(motif, "Le motif de suspension");
        RakireAlliance alliance = alliance(allianceId);

        alliance.setActive(false);
        alliance.setSuspendedReason(raison);
        consigner(allianceId, moderateurId, AllianceEventAction.SUSPENDED, raison);

        Instant maintenant = Instant.now(clock);
        List<RakireDuel> concernes = duels.parAlliance(allianceId,
                List.of(DuelStatus.PENDING, DuelStatus.ACTIVE));

        for (RakireDuel duel : concernes) {
            if (duel.getStatus() == DuelStatus.PENDING) {
                duel.setStatus(DuelStatus.CANCELLED);
            } else {
                duel.setHiddenAt(maintenant);
            }
            prevenirLesParticipants(duel);
        }
        // Les salons aussi, avec le même effet immédiat et le même message neutre.
        int salonsRetires = salons.retirerPourAlliance(allianceId);
        log.info("Alliance {} suspendue : {} duel(s) et {} salon(s) retiré(s)", allianceId,
                concernes.size(), salonsRetires);
        return alliance;
    }

    @Transactional(readOnly = true)
    public List<AllianceEvent> journalDe(Integer allianceId) {
        return journal.findByAllianceIdOrderByCreatedAtDesc(allianceId);
    }

    // ---------------------------------------------------------------- suggestions

    /**
     * Enregistre une proposition de la communauté.
     *
     * <p>Elle n'apparaît nulle part publiquement et ne crée rien : elle entre dans une file
     * que le comité examine. C'est la seule façon d'ouvrir le catalogue sans ouvrir la
     * porte à n'importe quoi.
     */
    @Transactional
    public AllianceSuggestion proposer(UUID moi, String groupeA, String groupeB,
                                       String description, String sources) {
        String a = exiger(groupeA, "Le premier groupe");
        String b = exiger(groupeB, "Le second groupe");
        if (a.equalsIgnoreCase(b)) {
            throw new ApiException(ErrorCode.VALIDATION,
                    "Une alliance lie deux groupes distincts");
        }
        if (suggestions.existsBySuggestedByAndStatus(moi, SuggestionStatus.PENDING)) {
            // Une proposition en attente à la fois : le comité examine des dossiers, pas
            // une file alimentée par une seule personne.
            throw new ApiException(ErrorCode.VALIDATION,
                    "Vous avez déjà une proposition en cours d'examen");
        }

        AllianceSuggestion proposition = new AllianceSuggestion();
        proposition.setSuggestedBy(moi);
        proposition.setGroupAName(tronquer(a, NOM_MAX));
        proposition.setGroupBName(tronquer(b, NOM_MAX));
        proposition.setDescription(tronquer(description, DESCRIPTION_MAX));
        proposition.setSources(sources);
        return suggestions.save(proposition);
    }

    @Transactional(readOnly = true)
    public List<AllianceSuggestion> fileDesPropositions(int taille) {
        return suggestions.enAttente(SuggestionStatus.PENDING, PageRequest.of(0, taille));
    }

    /**
     * Statue sur une proposition.
     *
     * <p><strong>Accepter ne crée rien.</strong> La proposition est retenue, et un
     * modérateur crée ensuite l'alliance à la main, avec ses sources et ses sujets
     * interdits. Aucun chemin ne publie automatiquement une alliance.
     */
    /**
     * Tout le catalogue, pour le comité. {@code rakireAlliances} ne rend que les alliances
     * actives : une alliance qui naît inactive n'aurait jamais pu être retrouvée pour être
     * validée.
     */
    @Transactional(readOnly = true)
    public List<RakireAlliance> catalogue() {
        return alliances.findAllWithGroups();
    }

    @Transactional
    public AllianceSuggestion statuer(UUID moderateurId, UUID propositionId, boolean retenue,
                                      String note) {
        garde.exigerUnModerateurActif(moderateurId);
        AllianceSuggestion proposition = suggestions.findById(propositionId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Proposition introuvable"));

        if (proposition.getStatus() != SuggestionStatus.PENDING) {
            throw new ApiException(ErrorCode.VALIDATION, "Cette proposition a déjà été examinée");
        }
        proposition.setStatus(retenue ? SuggestionStatus.ACCEPTED : SuggestionStatus.REJECTED);
        proposition.setReviewedBy(moderateurId);
        proposition.setReviewedAt(Instant.now(clock));
        proposition.setReviewNote(note);
        return proposition;
    }

    // ------------------------------------------------------------------

    /**
     * Prévient les deux participants d'un duel retiré.
     *
     * <p>Message neutre, sans motif ni nom de groupe : la décision porte sur un catalogue,
     * la faire porter à des personnes serait injuste et potentiellement dangereux.
     */
    private void prevenirLesParticipants(RakireDuel duel) {
        for (UUID participant : List.of(duel.getChallenger().getId(), duel.getOpponent().getId())) {
            notifications.notifier(participant, null, NotificationType.DUEL_WITHDRAWN,
                    TargetType.DUEL, duel.getId(), null);
        }
    }

    private RakireGroup groupeOuCreation(String nom, RakireGroupType type, String pays) {
        String propre = tronquer(exiger(nom, "Le nom du groupe"), NOM_MAX);
        String codePays = pays == null || pays.isBlank() ? "BF" : pays.trim().toUpperCase();
        return groupes.findByNameAndCountryCode(propre, codePays).orElseGet(() -> {
            RakireGroup groupe = new RakireGroup();
            groupe.setName(propre);
            groupe.setCountryCode(codePays);
            groupe.setType(type == null ? RakireGroupType.ETHNIE : type);
            return groupes.save(groupe);
        });
    }

    private RakireAlliance alliance(Integer allianceId) {
        return alliances.findById(allianceId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Alliance introuvable"));
    }

    private void consigner(Integer allianceId, UUID moderateurId, AllianceEventAction action,
                           String motif) {
        AllianceEvent evenement = new AllianceEvent();
        evenement.setAllianceId(allianceId);
        evenement.setActorId(moderateurId);
        evenement.setAction(action);
        evenement.setReason(motif);
        journal.save(evenement);
    }

    private static String exiger(String valeur, String quoi) {
        String propre = valeur == null ? "" : valeur.trim();
        if (propre.isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION, quoi + " est obligatoire");
        }
        return propre;
    }

    private static String tronquer(String valeur, int max) {
        if (valeur == null) {
            return null;
        }
        String propre = valeur.trim();
        if (propre.isEmpty()) {
            return null;
        }
        return propre.length() <= max ? propre : propre.substring(0, max);
    }
}
