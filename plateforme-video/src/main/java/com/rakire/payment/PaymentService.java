package com.rakire.payment;

import com.rakire.domain.enums.LedgerKind;
import com.rakire.domain.enums.MobileMoneyProvider;
import com.rakire.domain.enums.PaymentPurpose;
import com.rakire.domain.enums.PaymentStatus;
import com.rakire.domain.enums.TicketStatus;
import com.rakire.domain.event.Ticket;
import com.rakire.domain.event.TicketType;
import com.rakire.domain.monetization.CoinPackage;
import com.rakire.domain.monetization.LedgerEntry;
import com.rakire.domain.monetization.Payment;
import com.rakire.domain.monetization.Wallet;
import com.rakire.domain.user.User;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.CoinPackageRepository;
import com.rakire.repository.LedgerEntryRepository;
import com.rakire.repository.PaymentRepository;
import com.rakire.repository.TicketRepository;
import com.rakire.repository.TicketTypeRepository;
import com.rakire.repository.UserRepository;
import com.rakire.repository.WalletRepository;
import com.rakire.domain.enums.UserStatus;
import com.rakire.security.AuthProperties;
import com.rakire.security.Hashing;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Paiements entrants Mobile Money : achat de pièces et de billets.
 *
 * <p>Le paiement se fait en <strong>deux temps</strong>, parce que l'opérateur travaille
 * ainsi : on lance la demande, l'utilisateur valide sur son téléphone, et l'opérateur nous
 * rappelle plus tard. Rien n'est crédité avant ce rappel — la mutation rend un paiement en
 * attente, jamais des pièces.
 *
 * <p><strong>Les places de spectacle sont réservées dès le lancement</strong>, pas à la
 * confirmation. Sans cela, deux acheteurs peuvent partir sur la dernière place et le second
 * échouerait <em>après</em> avoir payé. Mieux vaut refuser avant de prendre l'argent ; une
 * réservation abandonnée est rendue par {@link PaymentExpiryJob}.
 */
@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentRepository payments;
    private final CoinPackageRepository packages;
    private final TicketTypeRepository ticketTypes;
    private final TicketRepository tickets;
    private final WalletRepository wallets;
    private final LedgerEntryRepository ledger;
    private final UserRepository users;
    private final MobileMoneyGateway gateway;
    private final PaymentStatusPublisher statuts;
    private final AuthProperties auth;
    private final Clock clock;

    public PaymentService(PaymentRepository payments, CoinPackageRepository packages,
                          TicketTypeRepository ticketTypes, TicketRepository tickets,
                          WalletRepository wallets, LedgerEntryRepository ledger,
                          UserRepository users, MobileMoneyGateway gateway,
                          PaymentStatusPublisher statuts, AuthProperties auth, Clock clock) {
        this.payments = payments;
        this.packages = packages;
        this.ticketTypes = ticketTypes;
        this.tickets = tickets;
        this.wallets = wallets;
        this.ledger = ledger;
        this.users = users;
        this.gateway = gateway;
        this.statuts = statuts;
        this.auth = auth;
        this.clock = clock;
    }

    /** Achat de pièces : lance le paiement, ne crédite rien. */
    @Transactional
    public Payment acheterDesPieces(UUID moi, Integer packageId, MobileMoneyProvider operateur,
                                    String telephone) {
        User acheteur = compte(moi);
        // Des pièces ne servent qu'à dépenser : l'âge est celui de la dépense, pas celui
        // de l'inscription.
        if (age(acheteur) < auth.minSpendingAge()) {
            throw new ApiException(ErrorCode.AGE_RESTRICTED,
                    "L'achat de pièces est réservé aux personnes de "
                            + auth.minSpendingAge() + " ans ou plus");
        }
        CoinPackage lot = packages.findById(packageId)
                .filter(CoinPackage::isActive)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Ce lot n'est pas disponible"));

        Payment paiement = new Payment();
        paiement.setUser(acheteur);
        paiement.setPurpose(PaymentPurpose.COINS);
        paiement.setCoinPackage(lot);
        paiement.setQuantity(1);
        paiement.setAmountXof(lot.getPriceXof());
        return lancer(paiement, operateur, telephone);
    }

    /**
     * Achat de billets : réserve les places, puis lance le paiement.
     *
     * <p>Le tarif est verrouillé le temps de la réservation. Deux achats simultanés sur la
     * dernière place s'ordonnent alors, et le second est refusé avant tout prélèvement.
     */
    @Transactional
    public Payment acheterDesBillets(UUID moi, Integer ticketTypeId, int quantite,
                                     MobileMoneyProvider operateur, String telephone) {
        if (quantite <= 0) {
            throw new ApiException(ErrorCode.VALIDATION, "La quantité doit être positive");
        }
        User acheteur = compte(moi);
        TicketType tarif = ticketTypes.findForUpdate(ticketTypeId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Ce tarif est introuvable"));

        if (tarif.getSold() + quantite > tarif.getQuantity()) {
            throw new ApiException(ErrorCode.SOLD_OUT,
                    "Il ne reste plus assez de places à ce tarif");
        }
        tarif.setSold(tarif.getSold() + quantite);

        Payment paiement = new Payment();
        paiement.setUser(acheteur);
        paiement.setPurpose(PaymentPurpose.TICKET);
        paiement.setTicketType(tarif);
        paiement.setQuantity(quantite);
        paiement.setAmountXof(tarif.getPriceXof() * quantite);
        return lancer(paiement, operateur, telephone);
    }

    /**
     * Prend acte de la réponse de l'opérateur.
     *
     * <p><strong>Idempotente</strong> : un opérateur rejoue ses callbacks jusqu'à recevoir
     * un accusé, et un paiement déjà conclu doit rester tel quel. Sans cela, un rejeu
     * créditerait deux fois le même achat — le défaut le plus coûteux que puisse avoir ce
     * module.
     *
     * @return le paiement dans son état final
     */
    @Transactional
    public Payment prendreActe(String externalRef, boolean reussi) {
        Payment paiement = payments.findForUpdateByExternalRef(externalRef)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Paiement introuvable"));

        if (paiement.getStatus() != PaymentStatus.PENDING) {
            log.info("Callback rejoué pour le paiement {} déjà {}",
                    paiement.getId(), paiement.getStatus());
            return paiement;
        }

        if (reussi) {
            paiement.setStatus(PaymentStatus.SUCCESS);
            paiement.setConfirmedAt(Instant.now(clock));
            crediter(paiement);
        } else {
            paiement.setStatus(PaymentStatus.FAILED);
            rendreLesPlaces(paiement);
        }

        statuts.publish(paiement.getId());
        return paiement;
    }

    @Transactional(readOnly = true)
    public Payment parId(UUID moi, UUID paiementId) {
        return payments.findById(paiementId)
                .filter(p -> p.getUser().getId().equals(moi))
                .orElse(null);
    }

    // ------------------------------------------------------------------

    /**
     * Enregistre le paiement en attente et sollicite l'opérateur.
     *
     * <p>Le paiement est enregistré <strong>avant</strong> l'appel : si l'opérateur répond
     * mal, ou pas du tout, la trace existe déjà et le rapprochement reste possible.
     */
    private Payment lancer(Payment paiement, MobileMoneyProvider operateur, String telephone) {
        paiement.setProvider(operateur.name());
        paiement.setStatus(PaymentStatus.PENDING);
        Payment enregistre = payments.save(paiement);

        MobileMoneyGateway.Initiation initiation = gateway.initier(operateur,
                exigerUnTelephone(telephone), enregistre.getAmountXof(),
                enregistre.getId().toString());

        enregistre.setExternalRef(initiation.externalRef());
        enregistre.setInstructions(initiation.instructions());
        return enregistre;
    }

    /** Applique ce que le paiement a acheté. Appelé une seule fois, sous transaction. */
    private void crediter(Payment paiement) {
        if (paiement.getPurpose() == PaymentPurpose.COINS) {
            crediterDesPieces(paiement);
        } else {
            emettreLesBillets(paiement);
        }
    }

    private void crediterDesPieces(Payment paiement) {
        UUID acheteurId = paiement.getUser().getId();
        Wallet portefeuille = portefeuilleDe(paiement.getUser());

        long pieces = paiement.getCoinPackage().getCoins();
        portefeuille.creditCoins(pieces);
        ledger.save(new LedgerEntry(acheteurId, LedgerKind.COIN_PURCHASE,
                pieces, -paiement.getAmountXof(), paiement.getId()));
    }

    /**
     * Émet les billets payés.
     *
     * <p>Les places ont déjà été décomptées au lancement : il n'y a plus rien à réserver
     * ici, seulement à matérialiser. Chaque billet porte un code aléatoire, non devinable,
     * qui sera le contenu du QR.
     *
     * <p>La vente est inscrite au grand livre au nom de <strong>l'organisateur</strong>,
     * puisque c'est lui qui encaisse.
     */
    private void emettreLesBillets(Payment paiement) {
        TicketType tarif = paiement.getTicketType();
        List<Ticket> emis = new ArrayList<>(paiement.getQuantity());

        for (int i = 0; i < paiement.getQuantity(); i++) {
            Ticket billet = new Ticket();
            billet.setTicketType(tarif);
            billet.setBuyer(paiement.getUser());
            billet.setPayment(paiement);
            billet.setCode(Hashing.randomToken(24));
            billet.setStatus(TicketStatus.VALID);
            emis.add(tickets.save(billet));
        }

        ledger.save(new LedgerEntry(paiement.getUser().getId(), LedgerKind.TICKET_PURCHASE,
                0, -paiement.getAmountXof(), paiement.getId()));
        ledger.save(new LedgerEntry(tarif.getEvent().getOrganizer().getId(),
                LedgerKind.TICKET_SALE, 0, paiement.getAmountXof(), paiement.getId()));
        log.info("{} billet(s) émis pour le paiement {}", emis.size(), paiement.getId());
    }

    /**
     * Le portefeuille de l'acheteur, verrouillé, créé s'il manque.
     *
     * <p>Un portefeuille est normalement ouvert à l'inscription. S'il manque malgré tout —
     * compte ancien, incident passé —, <strong>échouer ici serait le pire des choix</strong> :
     * l'argent a déjà quitté le compte de l'acheteur, et refuser le crédit le laisserait
     * débité sans rien recevoir. On l'ouvre donc, et on le signale.
     */
    private Wallet portefeuilleDe(User acheteur) {
        return wallets.findForUpdate(acheteur.getId()).orElseGet(() -> {
            log.warn("Portefeuille absent pour {}, ouvert à la confirmation du paiement",
                    acheteur.getId());
            return wallets.save(new Wallet(acheteur));
        });
    }

    /**
     * Rend les places d'un paiement qui n'a pas abouti.
     *
     * <p>Sans cela, une tentative abandonnée retiendrait des places pour toujours, et une
     * salle afficherait complet sans l'être.
     */
    void rendreLesPlaces(Payment paiement) {
        if (paiement.getPurpose() != PaymentPurpose.TICKET) {
            return;
        }
        ticketTypes.findForUpdate(paiement.getTicketType().getId()).ifPresent(tarif ->
                tarif.setSold(Math.max(tarif.getSold() - paiement.getQuantity(), 0)));
    }

    /**
     * Le compte, relu en base avec son statut : un jeton reste valide quinze minutes après
     * un bannissement (règle 4.4), et un paiement ne se lance pas pendant ce délai.
     */
    private User compte(UUID moi) {
        User user = users.findById(moi)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Ce compte est introuvable"));
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new ApiException(ErrorCode.ACCOUNT_DISABLED, "Ce compte ne peut pas payer");
        }
        return user;
    }

    private int age(User user) {
        LocalDate naissance = user.getBirthDate();
        if (naissance == null) {
            return 0;   // âge inconnu : on refuse plutôt que de supposer
        }
        return Period.between(naissance, LocalDate.now(clock.withZone(ZoneOffset.UTC))).getYears();
    }

    private static String exigerUnTelephone(String telephone) {
        String propre = telephone == null ? "" : telephone.trim();
        if (propre.isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION, "Indiquez le numéro à débiter");
        }
        return propre;
    }
}
