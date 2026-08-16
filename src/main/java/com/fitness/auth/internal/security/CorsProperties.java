package com.fitness.auth.internal.security;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Binding for {@code app.cors}. No default: the origins a deployment accepts differ on every
 * machine, and a list left over from somebody's laptop is a hole rather than a convenience. The
 * {@code dev} profile supplies the local one.
 */
@ConfigurationProperties("app.cors")
public final class CorsProperties {

    private List<String> allowedOrigins = List.of();

    public List<String> getAllowedOrigins() {
        return allowedOrigins;
    }

    public void setAllowedOrigins(List<String> allowedOrigins) {
        if (allowedOrigins.isEmpty()) {
            throw new IllegalArgumentException(
                    "FITNESS_CORS_ALLOWED_ORIGINS must list at least one origin, comma separated. "
                            + "See .env.example.");
        }
        List<String> copy = allowedOrigins.stream().map(String::strip).toList();
        if (copy.stream().anyMatch(origin -> origin.isBlank() || origin.contains("*"))) {
            throw new IllegalArgumentException(
                    "FITNESS_CORS_ALLOWED_ORIGINS must be explicit origins with no wildcards, "
                            + "but was " + copy + ". See .env.example.");
        }
        this.allowedOrigins = List.copyOf(copy);
    }
}
