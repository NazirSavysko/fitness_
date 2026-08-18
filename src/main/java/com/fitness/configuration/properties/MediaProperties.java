package com.fitness.configuration.properties;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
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
        @Min(1) @Max(512) @DefaultValue("10") int imageMaxSizeMb,
        /** docs/11 §11.3 lists mp4, mov and webm. {@code video/quicktime} is what a phone sends for mov. */
        @NotEmpty @DefaultValue({"video/mp4", "video/quicktime", "video/webm"})
        List<String> videoContentTypes,
        /** docs/11 §11.3 lists jpg, png, webp and heic. */
        @NotEmpty @DefaultValue({"image/jpeg", "image/png", "image/webp", "image/heic", "image/heif"})
        List<String> imageContentTypes,
        /** docs/11 §11.3: the client is warned before the video goes, not after. */
        @Min(1) @Max(365) @DefaultValue("7") int expiryWarningDays,
        /** docs/11 §11.4: a link is short-lived so that leaking it leaks almost nothing. */
        @Min(1) @Max(1440) @DefaultValue("15") int linkTtlMinutes,
        /** docs/11 §11.4: an upload that never confirmed still occupied storage. */
        @Min(1) @Max(168) @DefaultValue("24") int abandonedUploadHours,
        /** How many files one run of a cleanup job will touch, so a backlog cannot become one long transaction. */
        @Min(1) @Max(10000) @DefaultValue("500") int cleanupBatchSize
) {

    public long videoMaxSizeBytes() {
        return (long) videoMaxSizeMb * 1024 * 1024;
    }

    public long imageMaxSizeBytes() {
        return (long) imageMaxSizeMb * 1024 * 1024;
    }

    public Duration linkTtl() {
        return Duration.ofMinutes(linkTtlMinutes);
    }

    public Duration retention() {
        return Duration.ofDays(videoRetentionDays);
    }

    public Duration abandonedAfter() {
        return Duration.ofHours(abandonedUploadHours);
    }

    /** Normalised once here, so a configured {@code Video/MP4} still matches a declared {@code video/mp4}. */
    public Set<String> normalisedVideoContentTypes() {
        return normalise(videoContentTypes);
    }

    public Set<String> normalisedImageContentTypes() {
        return normalise(imageContentTypes);
    }

    private static Set<String> normalise(List<String> configured) {
        return configured.stream()
                .map(type -> type.strip().toLowerCase(Locale.ROOT))
                .filter(type -> !type.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }
}
