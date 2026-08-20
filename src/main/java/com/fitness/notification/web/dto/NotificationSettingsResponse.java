package com.fitness.notification.web.dto;

import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * What the settings screen shows (docs/12 §12.2).
 *
 * <p>{@code types} holds every type a person may switch off, with the value that applies now —
 * including the ones nobody has stored a row for. A client should not have to know which defaults
 * the server keeps.
 */
public record NotificationSettingsResponse(
        boolean optionalEnabled,
        boolean digestMode,
        SortedMap<String, Boolean> types
) {

    public NotificationSettingsResponse {
        types = new TreeMap<>(Map.copyOf(types));
    }
}
