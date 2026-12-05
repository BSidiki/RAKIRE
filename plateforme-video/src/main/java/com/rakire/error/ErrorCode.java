package com.rakire.error;

import org.springframework.graphql.execution.ErrorType;

/** Codes renvoyés au client dans extensions.code : l'app mobile s'appuie dessus, pas sur les messages. */
public enum ErrorCode {
    VALIDATION(ErrorType.BAD_REQUEST),
    NOT_FOUND(ErrorType.NOT_FOUND),
    TOO_MANY_REQUESTS(ErrorType.BAD_REQUEST),
    /** Curseur de pagination illisible : le client doit repartir du début. */
    INVALID_CURSOR(ErrorType.BAD_REQUEST),
    /** Action impossible parce qu'un blocage existe entre les deux personnes. */
    USER_BLOCKED(ErrorType.FORBIDDEN),
    /** Action sur soi-même là où elle n'a pas de sens (se suivre, se bloquer). */
    SELF_ACTION(ErrorType.BAD_REQUEST),
    /** Un défi attend déjà la réponse de cette personne : on ne relance pas en boucle. */
    DUEL_ALREADY_PENDING(ErrorType.BAD_REQUEST),
    /** L'invitation a expiré, été refusée ou annulée : on ne peut plus y répondre. */
    DUEL_INVITATION_CLOSED(ErrorType.BAD_REQUEST),
    /** Le vote de ce duel est clos : délai passé, duel terminé ou masqué. */
    DUEL_VOTING_CLOSED(ErrorType.BAD_REQUEST),
    /** Cette personne a déjà voté pour ce duel. */
    ALREADY_VOTED(ErrorType.BAD_REQUEST),
    /** Un salon attend déjà la réponse de cette personne : on ne relance pas en boucle. */
    ROOM_ALREADY_PENDING(ErrorType.BAD_REQUEST),
    /** L'invitation au salon a expiré, été refusée ou annulée. */
    ROOM_INVITATION_CLOSED(ErrorType.BAD_REQUEST),
    /** Un autre modérateur a déjà pris ce salon en charge. */
    ROOM_ALREADY_MODERATED(ErrorType.BAD_REQUEST),
    /** Le salon n'est pas (ou plus) ouvert à cette personne en ce moment. */
    ROOM_NOT_OPEN(ErrorType.BAD_REQUEST),
    /** Solde de pièces insuffisant pour cet envoi. */
    INSUFFICIENT_COINS(ErrorType.BAD_REQUEST),
    /** Gains insuffisants, ou montant en dessous du minimum de retrait. */
    INSUFFICIENT_EARNINGS(ErrorType.BAD_REQUEST),
    /** Plus de place à ce tarif : la billetterie est épuisée. */
    SOLD_OUT(ErrorType.BAD_REQUEST),
    /** Dépendance externe indisponible ou non configurée : réessayer plus tard a un sens. */
    SERVICE_UNAVAILABLE(ErrorType.INTERNAL_ERROR),
    /**
     * Écrire à cette personne n'est pas permis : blocage, préférence du destinataire, ou
     * restriction d'âge. Un seul code pour les trois, à dessein — distinguer les motifs
     * dirait au client si sa cible l'a bloqué, ce qu'il n'a pas à savoir.
     */
    MESSAGING_NOT_ALLOWED(ErrorType.FORBIDDEN),
    /** Format de fichier hors de la liste blanche de cet usage. */
    UPLOAD_TYPE_NOT_ALLOWED(ErrorType.BAD_REQUEST),
    /** Fichier plus gros que la limite de l'usage. */
    UPLOAD_TOO_LARGE(ErrorType.BAD_REQUEST),
    /** Objet absent du stockage, ou n'appartenant pas à l'utilisateur. */
    OBJECT_NOT_FOUND(ErrorType.NOT_FOUND),
    /** Le fichier envoyé n'est pas une vidéo exploitable. */
    INVALID_MEDIA(ErrorType.BAD_REQUEST),
    /** Le traitement de la vidéo a échoué : incident côté plateforme. */
    TRANSCODING_FAILED(ErrorType.INTERNAL_ERROR),
    /** La transcription automatique a échoué : la vidéo reste publiée, sans sous-titres. */
    TRANSCRIPTION_FAILED(ErrorType.INTERNAL_ERROR),
    /** Le flux d'un abonnement s'est interrompu : au client de se réabonner. */
    SUBSCRIPTION_FAILED(ErrorType.INTERNAL_ERROR),
    /** Opération réservée aux utilisateurs connectés. */
    UNAUTHENTICATED(ErrorType.UNAUTHORIZED),
    /** Utilisateur connecté, mais sans les droits requis. */
    FORBIDDEN(ErrorType.FORBIDDEN),

    INVALID_PHONE(ErrorType.BAD_REQUEST),
    /** Numéro valide, mais dans un pays que la plateforme ne dessert pas encore. */
    SMS_COUNTRY_NOT_SUPPORTED(ErrorType.BAD_REQUEST),
    /** Budget d'envoi de SMS épuisé : incident côté plateforme, pas faute de l'utilisateur. */
    SMS_BUDGET_EXHAUSTED(ErrorType.INTERNAL_ERROR),
    /** Le fournisseur de SMS a refusé ou n'a pas répondu : l'utilisateur peut réessayer. */
    SMS_SEND_FAILED(ErrorType.INTERNAL_ERROR),
    OTP_INVALID(ErrorType.BAD_REQUEST),
    OTP_EXPIRED(ErrorType.BAD_REQUEST),
    OTP_TOO_MANY_ATTEMPTS(ErrorType.BAD_REQUEST),
    REGISTRATION_REQUIRED(ErrorType.BAD_REQUEST),
    INVALID_REGISTRATION(ErrorType.BAD_REQUEST),
    USERNAME_TAKEN(ErrorType.BAD_REQUEST),
    UNDERAGE(ErrorType.FORBIDDEN),
    /** Action réservée à un âge supérieur à celui de l'inscription (argent, direct). */
    AGE_RESTRICTED(ErrorType.FORBIDDEN),
    ACCOUNT_DISABLED(ErrorType.FORBIDDEN),
    INVALID_REFRESH_TOKEN(ErrorType.UNAUTHORIZED);

    private final ErrorType errorType;

    ErrorCode(ErrorType errorType) {
        this.errorType = errorType;
    }

    public ErrorType errorType() {
        return errorType;
    }
}
