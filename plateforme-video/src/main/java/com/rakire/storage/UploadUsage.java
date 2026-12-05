package com.rakire.storage;

/**
 * Nature d'un fichier envoyé. Détermine les règles applicables — taille, types acceptés —
 * et se retrouve dans la clé de l'objet, ce qui permet de vérifier plus tard qu'une clé
 * présentée correspond bien à l'usage attendu.
 */
public enum UploadUsage {

    VIDEO,
    AVATAR,
    MESSAGE_MEDIA,
    EVENT_COVER;

    /** Segment utilisé dans la clé de l'objet. */
    public String segment() {
        return name().toLowerCase().replace('_', '-');
    }
}
