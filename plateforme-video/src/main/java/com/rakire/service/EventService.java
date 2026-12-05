package com.rakire.service;

import com.rakire.domain.common.City;
import com.rakire.domain.enums.EventStatus;
import com.rakire.domain.enums.TicketStatus;
import com.rakire.domain.event.Event;
import com.rakire.domain.event.Ticket;
import com.rakire.domain.event.TicketType;
import com.rakire.domain.user.User;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.CityRepository;
import com.rakire.repository.EventRepository;
import com.rakire.repository.TicketRepository;
import com.rakire.repository.TicketTypeRepository;
import com.rakire.repository.UserRepository;
import com.rakire.storage.UploadService;
import com.rakire.storage.UploadUsage;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Événements et billetterie : création, publication, annulation, contrôle à l'entrée.
 *
 * <p><strong>L'achat n'est pas ici</strong> mais dans
 * {@link com.rakire.payment.PaymentService} : un billet ne peut pas exister sans
 * paiement, {@code tickets.payment_id} étant obligatoire. Ce service réserve et contrôle,
 * l'autre encaisse.
 */
@Service
public class EventService {

    private static final int TITRE_MAX = 150;
    private static final int LIEU_MAX = 200;

    /** Au-delà, une billetterie devient illisible ; en deçà de un, elle n'existe pas. */
    private static final int MAX_TARIFS = 10;

    private final EventRepository events;
    private final TicketTypeRepository ticketTypes;
    private final TicketRepository tickets;
    private final CityRepository cities;
    private final UserRepository users;
    private final UploadService uploads;
    private final Clock clock;
    private final com.rakire.payment.PayoutService retraits;

    private static final org.slf4j.Logger log =
            org.slf4j.LoggerFactory.getLogger(EventService.class);

    public EventService(EventRepository events, TicketTypeRepository ticketTypes,
                        TicketRepository tickets, CityRepository cities,
                        UserRepository users, UploadService uploads, Clock clock,
                        com.rakire.payment.PayoutService retraits) {
        this.events = events;
        this.ticketTypes = ticketTypes;
        this.tickets = tickets;
        this.cities = cities;
        this.users = users;
        this.uploads = uploads;
        this.clock = clock;
        this.retraits = retraits;
    }

    /** Un tarif proposé à la création. */
    public record TarifDemande(String name, long priceXof, int quantity) {}

    public record Page(List<Event> items, String nextCursor, boolean hasMore) {}

    /**
     * Crée un événement, en brouillon.
     *
     * <p>Jamais publié d'emblée : l'organisateur doit pouvoir relire ses tarifs avant que
     * quiconque puisse acheter. Une erreur de prix sur un événement déjà en vente ne se
     * rattrape qu'en remboursant.
     */
    @Transactional
    public Event creer(UUID moi, String titre, String description, String lieu, Integer villeId,
                       Instant debut, Instant fin, String cleAffiche, List<TarifDemande> tarifs) {

        User organisateur = users.findById(moi)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Ce compte est introuvable"));
        City ville = cities.findById(villeId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Cette ville est introuvable"));

        if (debut == null || debut.isBefore(Instant.now(clock))) {
            throw new ApiException(ErrorCode.VALIDATION,
                    "La date de début doit être dans le futur");
        }
        if (fin != null && fin.isBefore(debut)) {
            throw new ApiException(ErrorCode.VALIDATION, "La fin ne peut pas précéder le début");
        }
        if (tarifs == null || tarifs.isEmpty() || tarifs.size() > MAX_TARIFS) {
            throw new ApiException(ErrorCode.VALIDATION,
                    "Indiquez entre 1 et " + MAX_TARIFS + " tarifs");
        }

        Event evenement = new Event();
        evenement.setOrganizer(organisateur);
        evenement.setTitle(exiger(titre, TITRE_MAX, "Le titre"));
        evenement.setDescription(description);
        evenement.setVenue(exiger(lieu, LIEU_MAX, "Le lieu"));
        evenement.setCity(ville);
        // L'affiche est vérifiée — format réel compris — puis recopiée dans le bucket
        // public : elle est faite pour être vue de tous. Garder la clé du brut, comme avant,
        // donnait une adresse publique vers un fichier resté dans le bucket privé, donc une
        // affiche qui ne s'affichait jamais (le même défaut que l'avatar, R18).
        evenement.setCoverKey(cleAffiche == null || cleAffiche.isBlank()
                ? null
                : uploads.publier(moi, UploadUsage.EVENT_COVER, cleAffiche.trim()));
        evenement.setStartsAt(debut);
        evenement.setEndsAt(fin);
        evenement.setStatus(EventStatus.DRAFT);
        Event enregistre = events.save(evenement);

        tarifs.forEach(tarif -> ticketTypes.save(creerTarif(enregistre, tarif)));
        return enregistre;
    }

    /** Met l'événement en vente. Sans retour en arrière : des billets peuvent partir aussitôt. */
    @Transactional
    public Event publier(UUID moi, UUID evenementId) {
        Event evenement = mien(moi, evenementId);
        if (evenement.getStatus() != EventStatus.DRAFT) {
            throw new ApiException(ErrorCode.VALIDATION, "Cet événement n'est plus un brouillon");
        }
        evenement.setStatus(EventStatus.PUBLISHED);
        return evenement;
    }

    /**
     * Annule l'événement, invalide les billets vendus et engage leur remboursement.
     *
     * <p>Dans cet ordre, et c'est important : les billets sont d'abord invalidés pour
     * qu'aucun ne passe le contrôle à l'entrée. Laisser entrer avec le billet d'un
     * événement annulé serait pire que de rembourser en retard.
     *
     * <p>Un remboursement par <strong>paiement</strong> et non par billet : qui a pris
     * trois places a payé une fois, et doit être remboursé une fois.
     */
    @Transactional
    public Event annuler(UUID moi, UUID evenementId) {
        Event evenement = mien(moi, evenementId);
        if (evenement.getStatus() == EventStatus.CANCELLED) {
            return evenement;   // idempotent
        }
        evenement.setStatus(EventStatus.CANCELLED);

        // Relevés AVANT l'annulation, et copiés en valeurs simples : l'annulation vide le
        // contexte de persistance (clearAutomatically), ce qui détacherait les entités
        // lues ici et rendrait toute navigation impossible ensuite.
        List<ARembourser> aRembourser =
                tickets.paiementsARembourser(evenementId, TicketStatus.VALID,
                                com.rakire.domain.enums.PaymentStatus.SUCCESS)
                        .stream()
                        .map(p -> new ARembourser(p.getUser().getId(), p.getAmountXof(),
                                p.getProvider(), p.getId()))
                        .toList();

        tickets.annulerPourEvenement(evenementId, TicketStatus.CANCELLED, TicketStatus.VALID);
        aRembourser.forEach(this::rembourser);
        return evenement;
    }

    /**
     * Engage le remboursement d'un paiement.
     *
     * <p>Un opérateur illisible n'interrompt pas l'annulation : l'événement doit être
     * annulé et les billets invalidés quoi qu'il arrive — laisser entrer avec un billet
     * périmé serait pire. Le remboursement manquant est signalé pour reprise à la main.
     */
    private record ARembourser(UUID beneficiaireId, long montantXof, String operateur,
                               UUID paiementId) {}

    private void rembourser(ARembourser aRembourser) {
        try {
            retraits.rembourser(aRembourser.beneficiaireId(), aRembourser.montantXof(),
                    com.rakire.domain.enums.MobileMoneyProvider.valueOf(
                            aRembourser.operateur()),
                    aRembourser.paiementId());
        } catch (RuntimeException e) {
            log.error("Remboursement non engagé pour le paiement {} ({} XOF) : {} — à reprendre",
                    aRembourser.paiementId(), aRembourser.montantXof(), e.toString());
        }
    }

    /**
     * Un événement, tel que ce lecteur peut le voir.
     *
     * <p>Un brouillon n'est visible que de son organisateur : c'est le temps où il relit ses
     * tarifs avant que quiconque ne le voie. Pour les autres, il n'existe pas encore.
     */
    @Transactional(readOnly = true)
    public Event parId(UUID evenementId, UUID lecteurId) {
        return events.findById(evenementId)
                .filter(e -> e.getStatus() != EventStatus.DRAFT
                        || e.getOrganizer().getId().equals(lecteurId))
                .orElse(null);
    }

    /** Mes événements, tous statuts confondus, le plus récemment créé d'abord. */
    @Transactional(readOnly = true)
    public Page mesEvenements(UUID moi, Instant apresDate, UUID apresId, int taille) {
        PageRequest page = PageRequest.of(0, taille + 1);
        List<Event> trouves = apresDate == null
                ? events.organisesFirst(moi, page)
                : events.organisesAfter(moi, apresDate, apresId, page);

        boolean encore = trouves.size() > taille;
        List<Event> items = encore ? trouves.subList(0, taille) : trouves;
        if (items.isEmpty()) {
            return new Page(List.of(), null, false);
        }
        Event dernier = items.get(items.size() - 1);
        String suivant = encore
                ? com.rakire.graphql.Cursors.encode(dernier.getCreatedAt(), dernier.getId())
                : null;
        return new Page(List.copyOf(items), suivant, encore);
    }

    /** Événements à venir d'une ville, le plus proche d'abord. */
    @Transactional(readOnly = true)
    public Page aVenir(Integer villeId, Instant apresDate, UUID apresId, int taille) {
        PageRequest page = PageRequest.of(0, taille + 1);
        Instant maintenant = Instant.now(clock);
        List<Event> trouves = apresDate == null
                ? events.aVenirFirst(villeId, EventStatus.PUBLISHED, maintenant, page)
                : events.aVenirAfter(villeId, EventStatus.PUBLISHED, maintenant,
                        apresDate, apresId, page);

        boolean encore = trouves.size() > taille;
        List<Event> items = encore ? trouves.subList(0, taille) : trouves;
        if (items.isEmpty()) {
            return new Page(List.of(), null, false);
        }
        Event dernier = items.get(items.size() - 1);
        String suivant = encore
                ? com.rakire.graphql.Cursors.encode(dernier.getStartsAt(), dernier.getId())
                : null;
        return new Page(List.copyOf(items), suivant, encore);
    }

    @Transactional(readOnly = true)
    public List<Ticket> mesBillets(UUID moi) {
        return tickets.findByBuyerIdOrderByCreatedAtDesc(moi);
    }

    @Transactional(readOnly = true)
    public List<TicketType> tarifsDe(UUID evenementId) {
        return ticketTypes.findByEventIdOrderByPriceXofAsc(evenementId);
    }

    /**
     * Contrôle d'un billet à l'entrée, par scan du code.
     *
     * <p>Réservé à l'organisateur de l'événement concerné : un organisateur ne valide pas
     * les billets d'un autre.
     *
     * <p><strong>Un billet ne se valide qu'une fois.</strong> C'est tout l'intérêt du
     * contrôle : accepter un second passage laisserait entrer deux personnes avec la même
     * capture d'écran.
     */
    @Transactional
    public Ticket valider(UUID moi, String code) {
        Ticket billet = tickets.findByCode(code == null ? "" : code.trim())
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Billet introuvable"));

        Event evenement = billet.getTicketType().getEvent();
        if (!evenement.getOrganizer().getId().equals(moi)) {
            throw new ApiException(ErrorCode.NOT_FOUND, "Billet introuvable");
        }
        if (billet.getStatus() != TicketStatus.VALID) {
            throw new ApiException(ErrorCode.VALIDATION, switch (billet.getStatus()) {
                case USED -> "Ce billet a déjà été utilisé";
                case REFUNDED -> "Ce billet a été remboursé";
                default -> "Ce billet n'est plus valable";
            });
        }
        billet.setStatus(TicketStatus.USED);
        billet.setUsedAt(Instant.now(clock));
        return billet;
    }

    // ------------------------------------------------------------------

    private TicketType creerTarif(Event evenement, TarifDemande tarif) {
        if (tarif.priceXof() < 0) {
            throw new ApiException(ErrorCode.VALIDATION, "Un prix ne peut pas être négatif");
        }
        if (tarif.quantity() <= 0) {
            throw new ApiException(ErrorCode.VALIDATION, "Une quantité doit être positive");
        }
        TicketType type = new TicketType();
        type.setEvent(evenement);
        type.setName(exiger(tarif.name(), 60, "Le nom du tarif"));
        type.setPriceXof(tarif.priceXof());
        type.setQuantity(tarif.quantity());
        return type;
    }

    private Event mien(UUID moi, UUID evenementId) {
        return events.findById(evenementId)
                .filter(e -> e.getOrganizer().getId().equals(moi))
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Cet événement est introuvable"));
    }

    private static String exiger(String valeur, int max, String quoi) {
        String propre = valeur == null ? "" : valeur.trim();
        if (propre.isEmpty() || propre.length() > max) {
            throw new ApiException(ErrorCode.VALIDATION,
                    quoi + " doit faire entre 1 et " + max + " caractères");
        }
        return propre;
    }
}
