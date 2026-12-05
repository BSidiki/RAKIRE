package com.rakire.redis;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Interrupteur des fonctionnalités qui dépendent de Redis.
 *
 * <p>Chacune existe en deux versions : une en mémoire, correcte sur une seule instance, et
 * une sur Redis, correcte à plusieurs. Le choix se fait ici, au démarrage, et nulle part
 * ailleurs : aucun service métier ne sait lequel il utilise.
 *
 * <p><strong>Une seule propriété pour les trois</strong> — débit, notifications, fil. Un
 * interrupteur par fonctionnalité laisserait déployer une combinaison à moitié correcte,
 * par exemple des quotas partagés mais des notifications enfermées dans une instance, et
 * personne ne s'en apercevrait avant une plainte d'utilisateur.
 *
 * @param enabled   à {@code false}, tout fonctionne en mémoire : correct sur une instance,
 *                  faux dès la deuxième (voir R14 et R26 dans {@code docs/RISQUES.md})
 * @param keyPrefix préfixe de toutes les clés, pour que deux environnements partageant un
 *                  serveur par erreur ne se mélangent pas
 */
@ConfigurationProperties(prefix = "app.redis")
public record RedisFeatures(boolean enabled, String keyPrefix) {

    public RedisFeatures {
        if (keyPrefix == null || keyPrefix.isBlank()) {
            throw new IllegalStateException("app.redis.key-prefix est obligatoire");
        }
    }

    /** Clé complète, préfixée par l'environnement : {@code rakire:debit:ip:1.2.3.4}. */
    public String key(String espace, String suffixe) {
        return keyPrefix + ':' + espace + ':' + suffixe;
    }

    /** Nom de canal, préfixé comme les clés. */
    public String channel(String nom) {
        return keyPrefix + ':' + nom;
    }
}
