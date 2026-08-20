package com.fitness.notification.web.dto;

import jakarta.validation.constraints.NotNull;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * A change to the settings. Anything omitted stays as it was.
 *
 * <p>The keys of {@code types} are {@code NotificationType} names. An unknown one is rejected, and
 * so is switching off a security type — docs/52 §9 wants that refused rather than accepted and
 * ignored.
 */
public record NotificationSettingsRequest(
        @Nullable Boolean optionalEnabled,
        @Nullable Boolean digestMode,
        @Nullable Map<String, @NotNull Boolean> types
) {
}
