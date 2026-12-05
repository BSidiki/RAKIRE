package com.rakire.payment;

import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Le rappel de l'opérateur, point le plus exposé de la plateforme.
 *
 * <p>Sans base ni contexte Spring : ce qui se vérifie ici est le portier — qui est accepté,
 * qui est refusé, et ce qu'on répond. Le crédit lui-même est couvert par
 * {@link PaymentServiceTest}.
 */
class PaymentCallbackTest {

    private static final String SECRET = "secret-partage-avec-l-operateur";

    /** Compte les prises en compte, et peut simuler une référence inconnue. */
    private static class ServiceEspion extends PaymentService {
        final AtomicInteger appels = new AtomicInteger();
        boolean referenceInconnue;

        ServiceEspion() {
            super(null, null, null, null, null, null, null, null, null, null, null);
        }

        @Override
        public com.rakire.domain.monetization.Payment prendreActe(String ref, boolean ok) {
            appels.incrementAndGet();
            if (referenceInconnue) {
                throw new ApiException(ErrorCode.NOT_FOUND, "Paiement introuvable");
            }
            return null;
        }
    }

    @Test
    @DisplayName("Sans secret, le rappel est refusé")
    void secretAbsent() {
        ServiceEspion service = new ServiceEspion();

        ResponseEntity<Void> reponse = controleur(service, SECRET)
                .callback(null, requete("ref-1", "SUCCESS"));

        assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(service.appels).hasValue(0);
    }

    @Test
    @DisplayName("Avec un mauvais secret, le rappel est refusé")
    void mauvaisSecret() {
        ServiceEspion service = new ServiceEspion();

        ResponseEntity<Void> reponse = controleur(service, SECRET)
                .callback("pas-le-bon", requete("ref-1", "SUCCESS"));

        assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(service.appels).hasValue(0);
    }

    @Test
    @DisplayName("Sans secret configuré, l'endpoint refuse tout")
    void secretNonConfigure() {
        // Refus par défaut : un secret oublié en production ne doit pas ouvrir la porte
        // à qui voudrait se créditer des pièces.
        ServiceEspion service = new ServiceEspion();

        ResponseEntity<Void> reponse = controleur(service, "")
                .callback("n-importe-quoi", requete("ref-1", "SUCCESS"));

        assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(service.appels).hasValue(0);
    }

    @Test
    @DisplayName("Avec le bon secret, le rappel est pris en compte")
    void secretValide() {
        ServiceEspion service = new ServiceEspion();

        ResponseEntity<Void> reponse = controleur(service, SECRET)
                .callback(SECRET, requete("ref-1", "SUCCESS"));

        assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(service.appels).hasValue(1);
    }

    @Test
    @DisplayName("Une référence sans valeur est refusée sans toucher au service")
    void referenceVide() {
        ServiceEspion service = new ServiceEspion();

        ResponseEntity<Void> reponse = controleur(service, SECRET)
                .callback(SECRET, requete("   ", "SUCCESS"));

        assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(service.appels).hasValue(0);
    }

    @Test
    @DisplayName("Une référence inconnue reçoit tout de même un accusé de réception")
    void referenceInconnueAccusee() {
        // Un opérateur qui ne reçoit pas d'accusé réessaie indéfiniment : mieux vaut
        // accuser réception et consigner l'anomalie que subir une boucle de rappels.
        ServiceEspion service = new ServiceEspion();
        service.referenceInconnue = true;

        ResponseEntity<Void> reponse = controleur(service, SECRET)
                .callback(SECRET, requete("ref-fantome", "SUCCESS"));

        assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    // ------------------------------------------------------------------

    private static PaymentCallbackController.CallbackRequest requete(String ref, String statut) {
        return new PaymentCallbackController.CallbackRequest(ref, statut);
    }

    private static PaymentCallbackController controleur(PaymentService service, String secret) {
        return new PaymentCallbackController(service, new PayoutEspion(),
                new PaymentProperties(Duration.ofHours(2), secret));
    }

    /** Les versements ne sont pas l'objet de ces cas : une doublure inerte suffit. */
    private static class PayoutEspion extends PayoutService {
        PayoutEspion() {
            super(null, null, null, null, null, null, null);
        }
    }
}
