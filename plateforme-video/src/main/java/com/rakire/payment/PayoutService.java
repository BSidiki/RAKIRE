package com.rakire.payment;

import com.rakire.domain.enums.LedgerKind;
import com.rakire.domain.enums.MobileMoneyProvider;
import com.rakire.domain.enums.PayoutStatus;
import com.rakire.domain.enums.UserStatus;
import com.rakire.domain.monetization.LedgerEntry;
import com.rakire.domain.monetization.Payout;
import com.rakire.domain.monetization.Wallet;
import com.rakire.domain.user.User;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.LedgerEntryRepository;
import com.rakire.repository.PayoutRepository;
import com.rakire.repository.UserRepository;
import com.rakire.repository.WalletRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

/**
 * Retraits des gains, et remboursements.
 *
 * <p>C'est le sens où <strong>l'argent quitte la plateforme</strong>, et le seul endroit où
 * une erreur ne se rattrape pas par une écriture inverse : il faudrait redemander la somme
 * à quelqu'un qui l'a déjà reçue.
 *
 * <p>D'où deux principes. Les gains sont <strong>débités à la demande</strong>, pas au
 * versement : sans cela, un créateur pourrait demander trois retraits de tout son solde
 * avant que le premier n'aboutisse. Et un versement qui échoue <strong>rend</strong> la
 * somme, par une écriture au grand livre, jamais en effaçant la précédente.
 */
@Service
public class PayoutService {

    private static final Logger log = LoggerFactory.getLogger(PayoutService.class);

    private final PayoutRepository payouts;
    private final WalletRepository wallets;
    private final LedgerEntryRepository ledger;
    private final UserRepository users;
    private final MobileMoneyGateway gateway;
    private final PayoutProperties properties;
    private final Clock clock;

    public PayoutService(PayoutRepository payouts, WalletRepository wallets,
                         LedgerEntryRepository ledger, UserRepository users,
                         MobileMoneyGateway gateway, PayoutProperties properties, Clock clock) {
        this.payouts = payouts;
        this.wallets = wallets;
        this.ledger = ledger;
        this.users = users;
        this.gateway = gateway;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Demande de retrait.
     *
     * <p>Le statut du compte est <strong>relu en base</strong> et pas déduit du jeton : un
     * JWT reste valide jusqu'à quinze minutes après un bannissement (règle 4.4), et ces
     * quinze minutes suffiraient à vider un solde.
     */
    @Transactional
    public Payout demander(UUID moi, long montantXof, MobileMoneyProvider operateur, String telephone) {
        User createur = users.findById(moi)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Ce compte est introuvable"));

        if (createur.getStatus() != UserStatus.ACTIVE) {
            throw new ApiException(ErrorCode.FORBIDDEN, "Ce compte ne peut pas demander de retrait");
        }
        if (age(createur) < properties.minAge()) {
            throw new ApiException(ErrorCode.FORBIDDEN,
                    "Le retrait est réservé aux personnes de " + properties.minAge() + " ans ou plus");
        }
        if (montantXof < properties.minAmountXof()) {
            throw new ApiException(ErrorCode.INSUFFICIENT_EARNINGS,
                    "Le retrait minimum est de " + properties.minAmountXof() + " XOF");
        }

        Wallet portefeuille = wallets.findForUpdate(moi)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Portefeuille introuvable"));
        if (portefeuille.getEarningsXof() < montantXof) {
            throw new ApiException(ErrorCode.INSUFFICIENT_EARNINGS, "Vos gains ne suffisent pas");
        }

        // Débité dès la demande : la somme est engagée tant que l'opérateur n'a pas
        // répondu, et ne peut pas être redemandée entre-temps.
        portefeuille.debitEarnings(montantXof);

        Payout retrait = enregistrer(createur, montantXof, operateur, exigerUnTelephone(telephone));
        ledger.save(new LedgerEntry(moi, LedgerKind.PAYOUT, 0, -montantXof, retrait.getId()));
        return retrait;
    }

    /**
     * Rembourse l'acheteur d'un billet annulé.
     *
     * <p>Versé sur le <strong>numéro du compte</strong>, et non sur celui qui a payé : ce
     * dernier n'est pas conservé (R39). Le minimum de retrait ne s'applique pas — un
     * remboursement n'est pas un retrait de gains, et bloquer un petit montant reviendrait
     * à garder l'argent de quelqu'un.
     */
    @Transactional
    public Payout rembourser(UUID beneficiaireId, long montantXof, MobileMoneyProvider operateur,
                             UUID reference) {
        if (montantXof <= 0) {
            throw new ApiException(ErrorCode.VALIDATION, "Un remboursement doit être positif");
        }
        // Rechargé ici plutôt que reçu en paramètre : l'appelant vient peut-être de vider
        // son contexte de persistance, et une entité détachée ne se lit plus.
        User beneficiaire = users.findById(beneficiaireId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Bénéficiaire introuvable"));

        Payout remboursement = enregistrer(beneficiaire, montantXof, operateur,
                beneficiaire.getPhone());
        ledger.save(new LedgerEntry(beneficiaireId, LedgerKind.REFUND, 0, montantXof, reference));
        log.info("Remboursement de {} XOF engagé pour {}", montantXof, beneficiaireId);
        return remboursement;
    }

    /**
     * Engage le versement auprès de l'opérateur.
     *
     * <p>Le passage en {@code PROCESSING} précède l'appel : si celui-ci échoue à mi-chemin,
     * le retrait n'est pas repris par le job suivant, et une somme n'est jamais versée deux
     * fois. Un versement bloqué en traitement se règle à la main, ce qui est de loin le
     * moindre mal.
     */
    @Transactional
    public void engager(UUID payoutId) {
        Payout retrait = payouts.findForUpdate(payoutId).orElse(null);
        if (retrait == null || retrait.getStatus() != PayoutStatus.REQUESTED) {
            return;
        }
        retrait.setStatus(PayoutStatus.PROCESSING);

        try {
            MobileMoneyGateway.Initiation initiation = gateway.verser(
                    MobileMoneyProvider.valueOf(retrait.getProvider()), retrait.getPhone(),
                    retrait.getAmountXof(), retrait.getId().toString());
            retrait.setExternalRef(initiation.externalRef());
        } catch (RuntimeException e) {
            // L'appel n'est pas parti : rien n'a quitté la plateforme, on peut rendre.
            log.warn("Versement {} non engagé, somme rendue : {}", payoutId, e.toString());
            echouer(retrait, "versement non engagé");
        }
    }

    /**
     * Prend acte de la réponse de l'opérateur.
     *
     * <p>Idempotente, comme pour les encaissements : un versement déjà conclu reste tel
     * quel. Rendre deux fois une somme échouée créditerait des gains qui n'existent pas.
     */
    @Transactional
    public Payout prendreActe(String externalRef, boolean reussi) {
        Payout retrait = payouts.findForUpdateByExternalRef(externalRef)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Versement introuvable"));

        if (retrait.getStatus() != PayoutStatus.PROCESSING) {
            log.info("Callback rejoué pour le versement {} déjà {}",
                    retrait.getId(), retrait.getStatus());
            return retrait;
        }

        if (reussi) {
            retrait.setStatus(PayoutStatus.PAID);
            retrait.setProcessedAt(Instant.now(clock));
        } else {
            echouer(retrait, "refusé par l'opérateur");
        }
        return retrait;
    }

    @Transactional(readOnly = true)
    public List<Payout> mesRetraits(UUID moi) {
        return payouts.findByUserIdOrderByCreatedAtDesc(moi);
    }

    @Transactional(readOnly = true)
    public List<Payout> aEngager(int combien) {
        return payouts.aEngager(PayoutStatus.REQUESTED,
                org.springframework.data.domain.PageRequest.of(0, combien));
    }

    // ------------------------------------------------------------------

    /**
     * Rend la somme engagée.
     *
     * <p>Par une écriture au grand livre, jamais en effaçant celle du départ : le grand
     * livre est en ajout seul (règle 4.3), et l'historique doit montrer que la somme est
     * partie puis revenue.
     */
    private void echouer(Payout retrait, String motif) {
        retrait.setStatus(PayoutStatus.FAILED);
        retrait.setProcessedAt(Instant.now(clock));

        UUID beneficiaireId = retrait.getUser().getId();
        wallets.findForUpdate(beneficiaireId).ifPresent(portefeuille ->
                portefeuille.creditEarnings(retrait.getAmountXof()));
        ledger.save(new LedgerEntry(beneficiaireId, LedgerKind.ADJUSTMENT, 0,
                retrait.getAmountXof(), retrait.getId()));
        log.info("Versement {} échoué ({}), {} XOF rendus",
                retrait.getId(), motif, retrait.getAmountXof());
    }

    private Payout enregistrer(User beneficiaire, long montantXof, MobileMoneyProvider operateur,
                               String telephone) {
        Payout retrait = new Payout();
        retrait.setUser(beneficiaire);
        retrait.setAmountXof(montantXof);
        retrait.setProvider(operateur.name());
        retrait.setPhone(telephone);
        retrait.setStatus(PayoutStatus.REQUESTED);
        return payouts.save(retrait);
    }

    private int age(User utilisateur) {
        LocalDate naissance = utilisateur.getBirthDate();
        if (naissance == null) {
            return 0;   // âge inconnu : on refuse plutôt que de supposer
        }
        return Period.between(naissance, LocalDate.now(clock.withZone(ZoneOffset.UTC))).getYears();
    }

    private static String exigerUnTelephone(String telephone) {
        String propre = telephone == null ? "" : telephone.trim();
        if (propre.isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION, "Indiquez le numéro à créditer");
        }
        return propre;
    }
}
