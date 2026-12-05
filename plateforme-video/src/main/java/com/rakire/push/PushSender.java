package com.rakire.push;

import java.util.List;

/**
 * Envoi de notifications push ; une implémentation par fournisseur.
 *
 * <p>Même principe que {@code SmsSender} : brancher un autre service revient à ajouter une
 * classe. La différence est le traitement des échecs — un SMS d'authentification qui ne
 * part pas doit échouer bruyamment, un push manqué ne doit <strong>rien</strong> casser.
 * Une implémentation ne lève donc pas : elle signale ce qu'elle n'a pas pu faire.
 */
public interface PushSender {

    /**
     * Envoie le message à ces appareils.
     *
     * @return les jetons que le fournisseur déclare <strong>définitivement</strong> invalides
     *         — application désinstallée, jeton révoqué. Ils seront oubliés. Une panne
     *         passagère ne doit jamais faire partie de cette liste, sous peine de
     *         déconnecter des appareils parfaitement valides.
     */
    List<String> send(List<String> jetons, PushMessage message);
}
