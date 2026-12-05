package com.rakire.auth;

public record OtpRequestResult(int expiresInSeconds, int retryAfterSeconds) {
}
