package com.rakire.graphql;

import com.rakire.domain.enums.GiftCategory;
import com.rakire.domain.enums.MobileMoneyProvider;
import com.rakire.domain.monetization.CoinPackage;
import com.rakire.domain.monetization.Gift;
import com.rakire.domain.monetization.GiftSend;
import com.rakire.domain.monetization.LedgerEntry;
import com.rakire.domain.monetization.Payment;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.domain.monetization.Payout;
import com.rakire.payment.PaymentService;
import com.rakire.payment.PayoutService;
import com.rakire.repository.CoinPackageRepository;
import com.rakire.repository.GiftRepository;
import com.rakire.repository.LedgerEntryRepository;
import com.rakire.service.GiftService;
import com.rakire.service.LiveService;
import org.springframework.data.domain.PageRequest;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Controller;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Pièces, cadeaux et paiements entrants. */
@Controller
public class MonetizationController {

    private static final int MAX_PAGE = 50;

    private final PaymentService paiements;
    private final PayoutService retraits;
    private final GiftService cadeaux;
    private final LiveService lives;
    private final CoinPackageRepository packages;
    private final GiftRepository gifts;
    private final LedgerEntryRepository ledger;

    public MonetizationController(PaymentService paiements, PayoutService retraits,
                                  GiftService cadeaux, LiveService lives,
                                  CoinPackageRepository packages, GiftRepository gifts,
                                  LedgerEntryRepository ledger) {
        this.paiements = paiements;
        this.retraits = retraits;
        this.cadeaux = cadeaux;
        this.lives = lives;
        this.packages = packages;
        this.gifts = gifts;
        this.ledger = ledger;
    }

    public record LedgerPage(List<LedgerEntry> items, String nextCursor, boolean hasMore) {}

    public record SendGiftInput(UUID receiverId, Integer giftId, Integer quantity,
                                UUID videoId, UUID liveId, UUID duelId) {}

    /** Public : les tarifs doivent être visibles avant de créer un compte. */
    @QueryMapping
    public List<CoinPackage> coinPackages() {
        return packages.findByActiveTrueOrderByPriceXofAsc();
    }

    /** Public. */
    @QueryMapping
    public List<Gift> gifts(@Argument GiftCategory category) {
        return category == null
                ? gifts.findByActiveTrueOrderByCoinCostAsc()
                : gifts.findByActiveTrueAndCategoryOrderByCoinCostAsc(category);
    }

    @QueryMapping
    @PreAuthorize("isAuthenticated()")
    public LedgerPage myTransactions(@Argument Integer first, @Argument String after,
                                     @AuthenticationPrincipal Jwt jwt) {
        int taille = taille(first);
        PageRequest page = PageRequest.of(0, taille + 1);
        UUID moi = moi(jwt);

        List<LedgerEntry> trouvees;
        if (after == null) {
            trouvees = ledger.pageFirst(moi, page);
        } else {
            String[] parties = Cursors.decode(after, 2);
            trouvees = ledger.pageAfter(moi, Instant.parse(parties[0]),
                    Long.valueOf(parties[1]), page);
        }

        boolean encore = trouvees.size() > taille;
        List<LedgerEntry> items = encore ? trouvees.subList(0, taille) : trouvees;
        if (items.isEmpty()) {
            return new LedgerPage(List.of(), null, false);
        }
        LedgerEntry derniere = items.get(items.size() - 1);
        String suivant = encore
                ? Cursors.encode(derniere.getCreatedAt(), derniere.getId())
                : null;
        return new LedgerPage(List.copyOf(items), suivant, encore);
    }

    @QueryMapping
    @PreAuthorize("isAuthenticated()")
    public Payment payment(@Argument UUID id, @AuthenticationPrincipal Jwt jwt) {
        return paiements.parId(moi(jwt), id);
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public Payment buyCoins(@Argument Integer packageId, @Argument MobileMoneyProvider provider,
                            @Argument String payerPhone, @AuthenticationPrincipal Jwt jwt) {
        return paiements.acheterDesPieces(moi(jwt), packageId, provider, payerPhone);
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public Payment buyTickets(@Argument Integer ticketTypeId, @Argument Integer quantity,
                              @Argument MobileMoneyProvider provider, @Argument String payerPhone,
                              @AuthenticationPrincipal Jwt jwt) {
        return paiements.acheterDesBillets(moi(jwt), ticketTypeId,
                quantity == null ? 1 : quantity, provider, payerPhone);
    }

    /**
     * Envoi d'un cadeau.
     *
     * <p>Quand il est offert pendant un direct, les spectateurs en sont avertis : c'est le
     * moment où un cadeau a le plus de sens, et le taire priverait le geste de son effet.
     */
    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public GiftSend sendGift(@Argument SendGiftInput input, @AuthenticationPrincipal Jwt jwt) {
        GiftSend envoi = cadeaux.sendGift(moi(jwt), input.receiverId(), input.giftId(),
                input.quantity() == null ? 1 : input.quantity(),
                input.videoId(), input.liveId(), input.duelId());

        if (input.liveId() != null) {
            lives.annoncerUnCadeau(input.liveId(), envoi);
        }
        return envoi;
    }

    @QueryMapping
    @PreAuthorize("isAuthenticated()")
    public List<Payout> myPayouts(@AuthenticationPrincipal Jwt jwt) {
        return retraits.mesRetraits(moi(jwt));
    }

    /**
     * Demande de retrait des gains.
     *
     * <p>Le statut du compte est relu en base, jamais déduit du jeton : celui-ci reste
     * valide jusqu'à quinze minutes après un bannissement, et ces quinze minutes
     * suffiraient à vider un solde (règle 4.4).
     */
    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public Payout requestPayout(@Argument Long amountXof, @Argument MobileMoneyProvider provider,
                                @Argument String phone, @AuthenticationPrincipal Jwt jwt) {
        return retraits.demander(moi(jwt), amountXof == null ? 0 : amountXof, provider, phone);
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
