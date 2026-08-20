package com.fitness.notification.internal.service;

import com.fitness.notification.internal.domain.NotificationType;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A change to the settings. Absent fields are left alone, which is what makes it safe for two
 * screens to write different halves of the same object.
 */
public record NotificationSettingsPatch(
        @Nullable Boolean optionalEnabled,
        @Nullable Boolean digestMode,
        Map<NotificationType, Boolean> types
) {

    public NotificationSettingsPatch {
        Objects.requireNonNull(types, "types");
        types = Map.copyOf(types);
    }
}
