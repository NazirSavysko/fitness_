package com.fitness.auth.internal.security;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Binding for {@code app.auth}. See {@code docs/27-auth.md} §27.11. */
@ConfigurationProperties("app.auth")
public record AuthProperties(
        @DefaultValue("fitness-app") String issuer,
        @DefaultValue("fitness-api") String audience,
        @DefaultValue("15m") Duration accessTokenTtl,
        @DefaultValue("30d") Duration refreshTokenTtl,
        @DefaultValue("./keys/app-private.pem") String privateKeyPath,
        @DefaultValue("./keys/app-public.pem") String publicKeyPath,
        @DefaultValue("false") boolean devAutoVerifyEmail
) {

    public AuthProperties {
        if (issuer.isBlank() || audience.isBlank()) {
            throw new IllegalArgumentException("app.auth.issuer and app.auth.audience must not be blank");
        }
        if (accessTokenTtl.isNegative() || accessTokenTtl.isZero() || accessTokenTtl.toMinutes() > 60) {
            throw new IllegalArgumentException("app.auth.access-token-ttl must be positive and at most one hour");
        }
        if (refreshTokenTtl.isNegative() || refreshTokenTtl.isZero() || refreshTokenTtl.toDays() > 90) {
            throw new IllegalArgumentException("app.auth.refresh-token-ttl must be positive and at most 90 days");
        }
        if (privateKeyPath.isBlank() || publicKeyPath.isBlank()) {
            throw new IllegalArgumentException("app.auth key paths must not be blank");
        }
    }
}
