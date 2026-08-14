package com.fitness.user.internal.service;

import com.fitness.user.internal.domain.LengthUnit;
import com.fitness.user.internal.domain.WeightUnit;
import java.time.Instant;
import java.util.UUID;

public record SettingsView(
        UUID userId,
        String language,
        String timezone,
        WeightUnit weightUnit,
        LengthUnit lengthUnit,
        boolean restTimerSound,
        boolean restTimerVibrate,
        Instant updatedAt,
        long version
) {
}
