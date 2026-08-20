package com.fitness.notification.internal.service;

import com.fitness.notification.internal.domain.NotificationType;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * What a person currently receives (docs/12 §12.2).
 *
 * <p>{@code types} holds an answer for every optional type, filled in with the default where no row
 * exists — the screen should not have to know which rows happen to be stored. Security types are
 * absent because there is nothing to decide about them.
 */
public record NotificationSettingsView(
        boolean optionalEnabled,
        boolean digestMode,
        SortedMap<NotificationType, Boolean> types
) {

    public NotificationSettingsView {
        types = new TreeMap<>(Map.copyOf(types));
    }
}
