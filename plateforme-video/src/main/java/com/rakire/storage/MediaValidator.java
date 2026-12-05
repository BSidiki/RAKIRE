package com.rakire.storage;

/**
 * Point d'extension pour la validation du contenu réel d'un fichier envoyé.
 *
 * <p><strong>Le type déclaré par le client ne prouve rien</strong> : {@code Content-Type}
 * est une simple chaîne, qu'un client modifié choisit librement. Un exécutable annoncé
 * {@code video/mp4} passerait tous les contrôles actuels.
 *
 * <p>L'implémentation en place ne vérifie que ce qui est vérifiable sans lire le fichier :
 * existence, appartenance et taille réelle. La vérification du format véritable — lecture
 * des premiers octets, sondage du conteneur — arrivera avec le worker FFmpeg, qui devra de
 * toute façon ouvrir le fichier. Tant qu'elle n'est pas là, <strong>rien du bucket privé ne
 * doit être recopié tel quel vers le bucket public</strong>.
 */
public interface MediaValidator {

    /**
     * @param info    métadonnées lues auprès du stockage, jamais celles déclarées par le client
     * @param usage   usage attendu
     * @throws com.rakire.error.ApiException si le fichier n'est pas acceptable
     */
    void validate(ObjectStorage.ObjectInfo info, UploadUsage usage);
}
