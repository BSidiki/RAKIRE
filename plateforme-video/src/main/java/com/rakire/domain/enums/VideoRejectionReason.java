package com.rakire.domain.enums;

/**
 * Motif d'un refus <strong>technique</strong> par le traitement vidéo. Jamais posé par la
 * modération : c'est ce qui distingue les deux usages du statut {@code REJECTED}.
 */
public enum VideoRejectionReason {
    TOO_LONG, NO_VIDEO_STREAM, UNREADABLE, PROCESSING_FAILED
}
