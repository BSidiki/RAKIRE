package com.rakire.live;

import com.rakire.security.Hashing;
import com.rakire.service.LiveIngestService;
import com.rakire.service.LiveProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Appels du serveur de diffusion (MediaMTX), en REST : c'est lui qui appelle, avec son
 * propre format (R33).
 *
 * <p>Comme le rappel des paiements : un <strong>secret partagé</strong> comparé en temps
 * constant — en paramètre {@code secret}, MediaMTX ne sachant pas ajouter d'en-tête à son
 * appel d'autorisation —, et un <strong>refus par défaut</strong> quand aucun secret n'est
 * configuré. Aucune réponse ne dit pourquoi elle refuse.
 */
@RestController
@RequestMapping("/api/live/hooks")
public class LiveHookController {

    private static final Logger log = LoggerFactory.getLogger(LiveHookController.class);

    private final LiveIngestService ingestion;
    private final LiveProperties properties;

    public LiveHookController(LiveIngestService ingestion, LiveProperties properties) {
        this.ingestion = ingestion;
        this.properties = properties;
    }

    /**
     * Ce que MediaMTX envoie pour chaque action à autoriser. Seuls les champs utiles sont
     * lus ; les autres (utilisateur, IP, protocole…) sont ignorés.
     */
    public record AuthRequest(String action, String path, String query) {}

    /**
     * Autorisation de publier. La lecture ne passe pas par ici : les directs sont publics,
     * et MediaMTX est configuré pour ne pas demander.
     */
    @PostMapping("/auth")
    public ResponseEntity<Void> auth(@RequestParam(value = "secret", required = false) String secret,
                                     @RequestBody(required = false) AuthRequest requete) {
        if (!secretValide(secret)) {
            log.warn("Appel du serveur de diffusion refusé : secret invalide ou absent");
            return refus();
        }
        if (requete == null || !"publish".equals(requete.action())) {
            return refus();
        }
        return ingestion.peutPublier(requete.path(), requete.query())
                ? ResponseEntity.ok().build()
                : refus();
    }

    /** Le flux d'un direct est lisible. */
    @PostMapping("/available")
    public ResponseEntity<Void> disponible(@RequestHeader(value = "X-Live-Secret", required = false) String secret,
                                           @RequestParam("path") String chemin) {
        if (!secretValide(secret)) {
            return refus();
        }
        ingestion.signalRecu(chemin);
        return ResponseEntity.ok().build();
    }

    /** Le flux d'un direct s'est interrompu. */
    @PostMapping("/unavailable")
    public ResponseEntity<Void> indisponible(@RequestHeader(value = "X-Live-Secret", required = false) String secret,
                                             @RequestParam("path") String chemin) {
        if (!secretValide(secret)) {
            return refus();
        }
        ingestion.signalPerdu(chemin);
        return ResponseEntity.ok().build();
    }

    private boolean secretValide(String recu) {
        String attendu = properties.hookSecret();
        return !attendu.isBlank() && recu != null && Hashing.constantTimeEquals(attendu, recu);
    }

    private static ResponseEntity<Void> refus() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
    }
}
