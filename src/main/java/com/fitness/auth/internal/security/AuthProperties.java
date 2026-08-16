package com.fitness.auth.internal.security;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Binding for {@code app.auth}. See {@code docs/27-auth.md} §27.11 and {@code docs/28} §28.6.
 *
 * <p>The signing key arrives either as a pair of paths or as a pair of base64 blobs — never both,
 * never neither. {@code ConfigurationGuard} enforces that before anything reads a key, because a
 * multi-line PEM does not survive an environment variable and platforms without a writable
 * filesystem have nowhere to put a file.
 */
@ConfigurationProperties("app.auth")
public record AuthProperties(
        @DefaultValue("fitness-app") String issuer,
        @DefaultValue("fitness-api") String audience,
        @DefaultValue("15m") Duration accessTokenTtl,
        @DefaultValue("30d") Duration refreshTokenTtl,
        @DefaultValue("") String privateKeyPath,
        @DefaultValue("") String publicKeyPath,
        @DefaultValue("") String privateKeyBase64,
        @DefaultValue("") String publicKeyBase64,
        @DefaultValue("false") boolean devAutoVerifyEmail
) {

    public AuthProperties {
        if (issuer.isBlank() || audience.isBlank()) {
            throw new IllegalArgumentException(
                    "AUTH_ISSUER and AUTH_AUDIENCE must not be blank. See .env.example.");
        }
        if (accessTokenTtl.isNegative() || accessTokenTtl.isZero() || accessTokenTtl.toMinutes() > 60) {
            throw new IllegalArgumentException(
                    "AUTH_ACCESS_TOKEN_TTL must be positive and at most one hour, but was "
                            + accessTokenTtl + ". See .env.example.");
        }
        if (refreshTokenTtl.isNegative() || refreshTokenTtl.isZero() || refreshTokenTtl.toDays() > 90) {
            throw new IllegalArgumentException(
                    "AUTH_REFRESH_TOKEN_TTL must be positive and at most 90 days, but was "
                            + refreshTokenTtl + ". See .env.example.");
        }
    }

    /** Whether the key pair is supplied as files rather than as base64 blobs. */
    public boolean usesKeyFiles() {
        return !privateKeyPath.isBlank();
    }
}
