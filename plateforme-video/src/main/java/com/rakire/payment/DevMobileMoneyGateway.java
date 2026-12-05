package com.rakire.payment;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rakire.domain.enums.MobileMoneyProvider;
import com.rakire.security.Hashing;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Développement uniquement : un opérateur Mobile Money simulé, qui <strong>rappelle
 * tout seul</strong>.
 *
 * <p>Aucun argent ne bouge et aucun téléphone ne sonne. Quelques secondes après la demande
 * — le temps qu'un vrai payeur valide sur son téléphone —, il appelle le callback de la
 * plateforme <strong>par HTTP</strong>, avec le secret partagé, exactement comme le ferait
 * l'opérateur : l'essai traverse donc la même porte, la même vérification et la même
 * idempotence qu'en production.
 *
 * <p>Pour essayer un refus : un numéro qui finit par {@code 99}. Le payeur « refuse » alors
 * sur son téléphone, et l'opérateur rappelle en échec.
 *
 * <p>Le rappel part <strong>après la validation</strong> de la transaction qui a lancé le
 * paiement : plus tôt, le callback chercherait une référence que la base ne connaît pas
 * encore.
 */
@Component
@Profile("dev")
public class DevMobileMoneyGateway implements MobileMoneyGateway {

    private static final Logger log = LoggerFactory.getLogger(DevMobileMoneyGateway.class);

    private final PaymentProperties properties;
    private final Environment environnement;
    private final Duration delai;
    private final ObjectMapper json = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5)).build();
    private final ScheduledExecutorService minuterie = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "operateur-simule");
        t.setDaemon(true);
        return t;
    });

    public DevMobileMoneyGateway(PaymentProperties properties, Environment environnement,
                                 @Value("${app.payment.dev-simulator.delay:5s}") Duration delai) {
        this.properties = properties;
        this.environnement = environnement;
        this.delai = delai;
    }

    @PreDestroy
    void arreter() {
        minuterie.shutdownNow();
    }

    @Override
    public Initiation initier(MobileMoneyProvider provider, String payerPhone, long amountXof,
                              String reference) {
        String externalRef = "dev-" + Hashing.randomToken(12);
        boolean refuse = refuse(payerPhone);
        log.warn("[DEV] Paiement simulé de {} XOF via {} — référence opérateur {}, {} dans {}",
                amountXof, provider, externalRef, refuse ? "refus" : "validation", delai);
        rappelerPlusTard("/api/payments/callback", externalRef, !refuse);
        return new Initiation(externalRef, "Paiement simulé : il sera "
                + (refuse ? "refusé" : "validé") + " automatiquement dans quelques secondes.");
    }

    @Override
    public Initiation verser(MobileMoneyProvider provider, String beneficiairePhone,
                             long amountXof, String reference) {
        String externalRef = "dev-versement-" + Hashing.randomToken(12);
        boolean refuse = refuse(beneficiairePhone);
        log.warn("[DEV] Versement simulé de {} XOF via {} — référence opérateur {}, {} dans {}",
                amountXof, provider, externalRef, refuse ? "échec" : "succès", delai);
        rappelerPlusTard("/api/payments/payouts/callback", externalRef, !refuse);
        return new Initiation(externalRef, "Versement simulé, référence " + externalRef);
    }

    /** Un numéro qui finit par 99 simule un refus du payeur ou un échec du versement. */
    static boolean refuse(String telephone) {
        return telephone != null && telephone.endsWith("99");
    }

    private void rappelerPlusTard(String chemin, String externalRef, boolean reussi) {
        Runnable programmer = () -> minuterie.schedule(() -> rappeler(chemin, externalRef, reussi),
                delai.toMillis(), TimeUnit.MILLISECONDS);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    programmer.run();
                }
            });
        } else {
            programmer.run();
        }
    }

    private void rappeler(String chemin, String externalRef, boolean reussi) {
        if (!properties.callbackConfigure()) {
            log.warn("[DEV] Rappel simulé non envoyé : app.payment.callback-secret est absent, "
                    + "le callback refuserait tout. Le paiement {} restera en attente.", externalRef);
            return;
        }
        String port = environnement.getProperty("local.server.port",
                environnement.getProperty("server.port", "8080"));
        try {
            String corps = json.writeValueAsString(
                    Map.of("externalRef", externalRef, "status", reussi ? "SUCCESS" : "FAILED"));
            HttpRequest requete = HttpRequest.newBuilder(URI.create("http://localhost:" + port + chemin))
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/json")
                    .header("X-Callback-Secret", properties.callbackSecret())
                    .POST(HttpRequest.BodyPublishers.ofString(corps))
                    .build();
            int statut = http.send(requete, HttpResponse.BodyHandlers.discarding()).statusCode();
            log.warn("[DEV] Rappel simulé {} pour {} : HTTP {}", reussi ? "SUCCESS" : "FAILED",
                    externalRef, statut);
        } catch (Exception e) {
            log.warn("[DEV] Rappel simulé en échec pour {} : {}", externalRef, e.toString());
        }
    }
}
