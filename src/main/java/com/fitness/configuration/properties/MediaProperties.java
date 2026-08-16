package com.fitness.configuration.properties;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * The file limits of docs/11 §11.3, which that document says are "system settings, changed without
 * changing code". They were constants until now.
 *
 * <p>Every one has a default because none of them is a secret and all of them are the same
 * everywhere until somebody decides otherwise.
 */
@Validated
@ConfigurationProperties("app.media")
public record MediaProperties(
        @Min(1) @Max(3600) @DefaultValue("60") int videoMaxDurationSec,
        @Min(1) @Max(2048) @DefaultValue("100") int videoMaxSizeMb,
        @Min(1) @Max(100) @DefaultValue("3") int videoPerWorkout,
        @Min(1) @Max(10000) @DefaultValue("30") int videoPerMonth,
        @Min(1) @Max(3650) @DefaultValue("90") int videoRetentionDays,
        @Min(1) @Max(512) @DefaultValue("10") int imageMaxSizeMb
) {

    public long videoMaxSizeBytes() {
        return (long) videoMaxSizeMb * 1024 * 1024;
    }

    public long imageMaxSizeBytes() {
        return (long) imageMaxSizeMb * 1024 * 1024;
    }
}
