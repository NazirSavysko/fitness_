package com.fitness.auth.web;

import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.core.env.Environment;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import com.fitness.auth.internal.security.DevelopmentProfiles;

/**
 * The refresh token cookie.
 *
 * <p>{@code HttpOnly} keeps it away from scripts, {@code SameSite=Strict} keeps it off cross-site
 * requests, and the path limits it to the auth endpoints so it is not attached to every API call.
 * {@code Secure} is dropped only while a development profile is active, so plain http on localhost
 * still works.
 */
@Component
@RequiredArgsConstructor
public class RefreshTokenCookies {

    public static final String COOKIE_NAME = "fitness_refresh_token";
    private static final String PATH = "/api/v1/auth";

    private final Environment environment;

    public ResponseCookie issue(String rawToken, Duration ttl) {
        return base(rawToken).maxAge(ttl).build();
    }

    public ResponseCookie clear() {
        return base("").maxAge(Duration.ZERO).build();
    }

    private ResponseCookie.ResponseCookieBuilder base(String value) {
        return ResponseCookie.from(COOKIE_NAME, value)
                .httpOnly(true)
                .secure(!DevelopmentProfiles.isDevelopment(environment))
                .sameSite("Strict")
                .path(PATH);
    }

    public static @Nullable String read(@Nullable String cookieValue) {
        return cookieValue == null || cookieValue.isBlank() ? null : cookieValue;
    }
}
