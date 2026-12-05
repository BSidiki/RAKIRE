package com.rakire.error;

import java.time.Duration;
import java.util.Map;

/** Erreur métier destinée au client : message lisible + code stable + détails éventuels. */
public class ApiException extends RuntimeException {

    private final ErrorCode code;
    private final Map<String, Object> details;

    public ApiException(ErrorCode code, String message) {
        this(code, message, Map.of());
    }

    public ApiException(ErrorCode code, String message, Map<String, Object> details) {
        super(message);
        this.code = code;
        this.details = details;
    }

    public static ApiException tooManyRequests(Duration retryAfter) {
        long seconds = Math.max(1, retryAfter.toSeconds());
        return new ApiException(ErrorCode.TOO_MANY_REQUESTS,
                "Trop de demandes, réessayez dans " + seconds + " secondes",
                Map.of("retryAfterSeconds", seconds));
    }

    public ErrorCode getCode() {
        return code;
    }

    public Map<String, Object> getDetails() {
        return details;
    }
}
