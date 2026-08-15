package com.fitness.auth.internal.token;

import java.time.Duration;
import java.util.Objects;
import java.util.UUID;

/** What a successful login or refresh produces. The raw refresh token never leaves this record. */
public record IssuedTokenPair(
        String accessToken,
        Duration accessTokenTtl,
        String refreshToken,
        Duration refreshTokenTtl,
        UUID sessionId
) {

    public IssuedTokenPair {
        Objects.requireNonNull(accessToken, "accessToken");
        Objects.requireNonNull(refreshToken, "refreshToken");
        Objects.requireNonNull(sessionId, "sessionId");
    }
}
