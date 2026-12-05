package com.rakire.domain.enums;

public enum NotificationType {
    NEW_FOLLOWER, LIKE, COMMENT, REPLY, MENTION, GIFT, LIVE_STARTED, DUEL_INVITE, DUEL_ACCEPTED, DUEL_RESULT, MESSAGE, EVENT, RANKING, SYSTEM,
    /** Un duel a été retiré : message neutre, sans motif ni nom de groupe. */
    DUEL_WITHDRAWN,
    /** Salons rakiré (V12). ROOM_WITHDRAWN est neutre, comme DUEL_WITHDRAWN. */
    ROOM_INVITE, ROOM_ACCEPTED, ROOM_WITHDRAWN
}
