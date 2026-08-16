package com.fitness.configuration.properties;

import jakarta.validation.constraints.NotBlank;
import java.net.URI;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Where this deployment lives. Used to build the links that go into emails, which is why a wrong
 * value is worth refusing to start over: a verification link pointing at localhost is a support
 * ticket per registration.
 */
@Validated
@ConfigurationProperties("app.url")
public record ApplicationUrlProperties(@NotBlank String publicUrl, @NotBlank String frontendUrl) {

    public ApplicationUrlProperties {
        requireAbsolute(publicUrl, "APP_PUBLIC_URL");
        requireAbsolute(frontendUrl, "APP_FRONTEND_URL");
    }

    private static void requireAbsolute(String value, String variable) {
        try {
            URI parsed = URI.create(value);
            if (parsed.getScheme() == null || parsed.getHost() == null) {
                throw new IllegalArgumentException("no scheme or host");
            }
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(
                    variable + " must be an absolute URL such as https://fitness.example.com, but was '"
                            + value + "'. See .env.example.");
        }
    }
}
