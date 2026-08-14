package com.fitness.auth.internal.security;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("fitness.cors")
public final class CorsProperties {

    private List<String> allowedOrigins = List.of("http://localhost:5173");

    public List<String> getAllowedOrigins() {
        return allowedOrigins;
    }

    public void setAllowedOrigins(List<String> allowedOrigins) {
        if (allowedOrigins.isEmpty()) {
            throw new IllegalArgumentException("fitness.cors.allowed-origins must not be empty");
        }
        List<String> copy = allowedOrigins.stream().map(String::strip).toList();
        if (copy.stream().anyMatch(origin -> origin.isBlank() || origin.contains("*"))) {
            throw new IllegalArgumentException("CORS origins must be explicit and must not contain wildcards");
        }
        this.allowedOrigins = List.copyOf(copy);
    }
}
