package com.fitness.configuration.properties;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * The limits of docs/10 §10.4, externalised per docs/28 like every other number the operator might
 * reasonably want to move without a deployment.
 *
 * <p>The defaults are the values docs/10 states, so an installation that configures nothing behaves
 * exactly as the document says.
 */
@Validated
@ConfigurationProperties("app.chat")
public record ChatProperties(
        // Bounded above by what the request bodies accept, so configuration can only tighten the
        // limit. A ceiling raised here alone would be rejected by validation before the service ever
        // saw it, and the operator would be left with a setting that silently does nothing.
        @Min(1) @Max(4000) @DefaultValue("4000") int messageMaxLength,
        @Min(1) @Max(2000) @DefaultValue("2000") int commentMaxLength,
        @Min(1) @Max(20) @DefaultValue("5") int attachmentsPerMessage,
        @Min(1) @Max(1000) @DefaultValue("30") int messagesPerMinute,
        @Min(1) @Max(200) @DefaultValue("50") int pageSize,
        @Min(1) @Max(500) @DefaultValue("200") int commentCountsPerRequest
) {
}
