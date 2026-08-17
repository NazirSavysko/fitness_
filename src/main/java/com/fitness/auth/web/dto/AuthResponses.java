package com.fitness.auth.web.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Every response body of the auth module.
 *
 * <p>No shape here carries a password, a password hash or a refresh token: the refresh token is
 * delivered as an HttpOnly cookie and never appears in a body a script could read.
 */
public final class AuthResponses {

    private AuthResponses() {
    }

    public record RegisteredResponse(UUID id, String email, boolean emailVerified) {
    }

    public record AccessTokenResponse(String accessToken, String tokenType, long expiresInSeconds) {

        public static AccessTokenResponse bearer(String accessToken, long expiresInSeconds) {
            return new AccessTokenResponse(accessToken, "Bearer", expiresInSeconds);
        }
    }

    public record SessionResponse(
            UUID id,
            Instant createdAt,
            Instant lastUsedAt,
            @Nullable String ipAddress,
            @Nullable String userAgent,
            boolean current
    ) {
    }

    public record SessionListResponse(List<SessionResponse> sessions) {

        public SessionListResponse {
            sessions = List.copyOf(sessions);
        }
    }

    /**
     * When the data actually goes. The client shows the date so a person can tell how long they have
     * to change their mind (docs/03 §3.2).
     */
    public record DeletionScheduledResponse(Instant erasedAfter) {
    }
}
