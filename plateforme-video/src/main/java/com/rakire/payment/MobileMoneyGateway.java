package com.rakire.payment;

import com.rakire.domain.enums.MobileMoneyProvider;

/**
 * Dialogue avec un opérateur Mobile Money ; une implémentation par opérateur.
 *
 * <p>Même principe que {@code SmsSender}. La différence tient au traitement des échecs :
 * un paiement qui ne part pas doit <strong>échouer bruyamment</strong>. Laisser croire à
 * un utilisateur que son achat est lancé alors que rien n'a quitté le serveur, c'est lui
 * faire attendre une confirmation qui n'arrivera jamais.
 *
 * <p>L'opérateur ne confirme pas dans la réponse : il rappelle la plateforme plus tard, sur
 * l'endpoint REST dédié (règle 4.3). Cette interface ne sert donc qu'à <strong>lancer</strong>
 * la demande, jamais à conclure.
 */
public interface MobileMoneyGateway {

    /**
     * Demande à l'opérateur de solliciter le payeur.
     *
     * @param provider   opérateur choisi
     * @param payerPhone numéro du payeur, au format international
     * @param amountXof  montant en francs CFA
     * @param reference  identifiant de notre paiement, à retrouver dans le callback
     * @return la référence de l'opérateur et la consigne à afficher au payeur
     */
    Initiation initier(MobileMoneyProvider provider, String payerPhone, long amountXof,
                       String reference);

    /**
     * @param externalRef  référence de l'opérateur, unique : c'est elle qui rend le
     *                     rapprochement et le rejeu du callback idempotents
     * @param instructions message à afficher, par exemple « Validez sur votre téléphone »
     */
    record Initiation(String externalRef, String instructions) {}

    /**
     * Envoie de l'argent vers un numéro : retrait d'un créateur, remboursement d'un billet.
     *
     * <p>Le sens inverse du précédent, et le plus risqué des deux : ici l'argent
     * <strong>quitte</strong> la plateforme. Une erreur ne se rattrape pas en annulant une
     * écriture — il faut redemander la somme à quelqu'un qui l'a reçue.
     *
     * <p>Comme pour un encaissement, l'opérateur ne conclut pas dans sa réponse : il
     * rappelle plus tard. La somme est donc engagée tant que la confirmation n'est pas
     * arrivée, jamais rendue d'office.
     *
     * @param reference identifiant de notre versement, à retrouver dans le callback
     */
    Initiation verser(MobileMoneyProvider provider, String beneficiairePhone, long amountXof,
                      String reference);
}
