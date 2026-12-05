package com.rakire.payment;

import com.rakire.security.Hashing;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Rappel de l'opérateur Mobile Money.
 *
 * <p>En REST et non en GraphQL (règle 4.3) : c'est l'opérateur qui appelle, avec son
 * propre format, et il n'a pas à connaître notre schéma.
 *
 * <p><strong>C'est le point le plus exposé de la plateforme</strong> : appelé depuis
 * l'extérieur, il crédite de l'argent. Trois protections, toutes nécessaires :
 * <ul>
 *   <li><strong>secret partagé</strong> comparé en temps constant. Sans lui, n'importe qui
 *       sur Internet déclarerait ses propres paiements réussis ;</li>
 *   <li><strong>idempotence</strong> par la référence de l'opérateur : ils rejouent leurs
 *       appels jusqu'à recevoir un accusé, et un rejeu ne doit jamais créditer deux fois ;</li>
 *   <li><strong>refus par défaut</strong> : sans secret configuré, l'endpoint refuse tout
 *       plutôt que de s'ouvrir.</li>
 * </ul>
 *
 * <p>Il répond {@code 200} dès que l'appel est pris en compte, y compris sur un rejeu :
 * un opérateur qui ne reçoit pas d'accusé réessaie indéfiniment.
 */
@RestController
@RequestMapping("/api/payments")
public class PaymentCallbackController {

    private static final Logger log = LoggerFactory.getLogger(PaymentCallbackController.class);

    private final PaymentService paiements;
    private final PayoutService retraits;
    private final PaymentProperties properties;

    public PaymentCallbackController(PaymentService paiements, PayoutService retraits,
                                     PaymentProperties properties) {
        this.paiements = paiements;
        this.retraits = retraits;
        this.properties = properties;
    }

    /**
     * @param externalRef référence de l'opérateur, celle rendue au lancement
     * @param status      {@code SUCCESS} si le payeur a validé ; tout le reste est un échec
     */
    public record CallbackRequest(String externalRef, String status) {}

    @PostMapping("/callback")
    public ResponseEntity<Void> callback(@RequestHeader(value = "X-Callback-Secret", required = false)
                                         String secret,
                                         @RequestBody CallbackRequest requete) {
        if (!secretValide(secret)) {
            // Rien dans le corps de la réponse : un attaquant n'apprend pas si la
            // référence existe, seulement que son secret ne vaut rien.
            log.warn("Callback de paiement refusé : secret invalide ou absent");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (requete == null || requete.externalRef() == null || requete.externalRef().isBlank()) {
            return ResponseEntity.badRequest().build();
        }

        try {
            paiements.prendreActe(requete.externalRef(), "SUCCESS".equalsIgnoreCase(requete.status()));
            return ResponseEntity.ok().build();
        } catch (RuntimeException e) {
            // Une référence inconnue n'est pas une erreur de l'opérateur : on accuse
            // réception pour qu'il cesse de réessayer, et on le consigne pour enquête.
            log.warn("Callback de paiement non traité pour la référence {} : {}",
                    requete.externalRef(), e.toString());
            return ResponseEntity.ok().build();
        }
    }

    /**
     * Rappel concernant un versement sortant : retrait ou remboursement.
     *
     * <p>Endpoint distinct de celui des encaissements, et non un champ « sens » dans le
     * même : confondre les deux ferait qu'une erreur de routage transformerait un
     * encaissement en versement, dans le pire des cas en créditant quelqu'un deux fois.
     */
    @PostMapping("/payouts/callback")
    public ResponseEntity<Void> payoutCallback(
            @RequestHeader(value = "X-Callback-Secret", required = false) String secret,
            @RequestBody CallbackRequest requete) {

        if (!secretValide(secret)) {
            log.warn("Callback de versement refusé : secret invalide ou absent");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (requete == null || requete.externalRef() == null || requete.externalRef().isBlank()) {
            return ResponseEntity.badRequest().build();
        }

        try {
            retraits.prendreActe(requete.externalRef(), "SUCCESS".equalsIgnoreCase(requete.status()));
            return ResponseEntity.ok().build();
        } catch (RuntimeException e) {
            log.warn("Callback de versement non traité pour la référence {} : {}",
                    requete.externalRef(), e.toString());
            return ResponseEntity.ok().build();
        }
    }

    /**
     * Comparaison en temps constant : une comparaison ordinaire s'arrête au premier
     * caractère différent, ce qui laisse deviner le secret caractère par caractère.
     */
    private boolean secretValide(String presente) {
        return properties.callbackConfigure()
                && presente != null
                && Hashing.constantTimeEquals(properties.callbackSecret(), presente);
    }
}
