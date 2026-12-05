package com.rakire.payment;

import com.rakire.domain.enums.MobileMoneyProvider;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Hors développement, tant qu'aucun opérateur n'est branché, l'achat échoue franchement.
 *
 * <p>C'est le contraire du choix fait pour les notifications push, et pour une bonne
 * raison : un push manqué ne coûte rien, un paiement qui semble parti alors que rien n'a
 * quitté le serveur laisse l'utilisateur attendre une confirmation qui ne viendra jamais.
 * Mieux vaut un refus immédiat et lisible.
 */
@Component
@Profile("!dev")
public class UnconfiguredMobileMoneyGateway implements MobileMoneyGateway {

    @Override
    public Initiation initier(MobileMoneyProvider provider, String payerPhone, long amountXof,
                              String reference) {
        throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE,
                "Le paiement Mobile Money n'est pas disponible pour le moment");
    }

    @Override
    public Initiation verser(MobileMoneyProvider provider, String beneficiairePhone,
                             long amountXof, String reference) {
        throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE,
                "Les versements Mobile Money ne sont pas disponibles pour le moment");
    }
}
