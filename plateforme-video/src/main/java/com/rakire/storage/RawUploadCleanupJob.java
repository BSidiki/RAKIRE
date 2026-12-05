package com.rakire.storage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * Suppression des fichiers bruts jamais utilisés.
 *
 * <p>Un utilisateur qui demande une URL d'envoi puis abandonne laisse un fichier dans le
 * bucket privé. Sans ménage, ces fichiers s'accumulent indéfiniment : coût de stockage,
 * mais surtout conservation de données personnelles sans raison.
 *
 * <p>La suppression porte sur l'âge, ce qui suffit ici : le bucket privé ne contient que du
 * brut, dont la version traitée a déjà été recopiée dans le bucket public. Sept jours
 * laissent de quoi rejouer un transcodage après incident.
 *
 * <p>Un job plutôt qu'une règle de cycle de vie du bucket : le comportement est alors le
 * même partout, et vérifiable par un test. Les règles de R2 seront configurées en plus,
 * comme filet de sécurité côté infrastructure — l'émulateur, lui, a des bugs connus sur ce
 * point.
 */
@Component
public class RawUploadCleanupJob {

    private static final Logger log = LoggerFactory.getLogger(RawUploadCleanupJob.class);

    private final ObjectStorage storage;
    private final StorageProperties properties;
    private final Clock clock;

    public RawUploadCleanupJob(ObjectStorage storage, StorageProperties properties, Clock clock) {
        this.storage = storage;
        this.properties = properties;
        this.clock = clock;
    }

    /** Aux heures creuses, après la purge des jetons d'authentification. */
    @Scheduled(cron = "0 45 3 * * *")
    public void purge() {
        purgerMaintenant();
    }

    /** Exposé pour les tests, qui ne peuvent pas attendre la nuit. */
    public int purgerMaintenant() {
        Instant limite = Instant.now(clock).minus(properties.rawRetention());
        List<ObjectStorage.ObjectInfo> anciens =
                storage.listOlderThan(properties.uploadsBucket(), "uploads/", limite);

        int supprimes = 0;
        for (ObjectStorage.ObjectInfo objet : anciens) {
            try {
                storage.delete(properties.uploadsBucket(), objet.key());
                supprimes++;
            } catch (RuntimeException e) {
                // Un échec isolé ne doit pas arrêter le ménage : le prochain passage réessaiera.
                log.warn("Suppression impossible pour {} : {}", objet.key(), e.getMessage());
            }
        }
        if (supprimes > 0) {
            log.info("Fichiers bruts supprimés : {} (plus vieux que {})", supprimes, properties.rawRetention());
        }
        return supprimes;
    }
}
