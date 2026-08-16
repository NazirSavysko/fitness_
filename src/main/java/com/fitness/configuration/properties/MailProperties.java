package com.fitness.configuration.properties;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * SMTP, from docs/28 §28.6.
 *
 * <p>Switching between Mailpit and a real provider is these eight values and nothing else — no code
 * change, no rebuild, no profile:
 *
 * <pre>
 * Mailpit          host=127.0.0.1  port=1025  auth=false  starttls=false
 * Real provider    host=smtp.…     port=587   auth=true   starttls=true
 * </pre>
 *
 * <p>Username and password are blank for Mailpit, which accepts anything, so neither is required.
 */
@Validated
@ConfigurationProperties("app.mail")
public record MailProperties(
        @NotBlank String host,
        @Min(1) @Max(65535) @DefaultValue("587") int port,
        @DefaultValue("") String username,
        @DefaultValue("") String password,
        @NotBlank @Email String from,
        @DefaultValue("Fitness") String fromName,
        @DefaultValue("true") boolean auth,
        @DefaultValue("true") boolean starttls
) {

    public MailProperties {
        if (auth && username.isBlank()) {
            throw new IllegalArgumentException(
                    "MAIL_USERNAME is required when MAIL_AUTH is true. "
                            + "Mailpit needs no authentication: set MAIL_AUTH=false. See .env.example.");
        }
    }
}
