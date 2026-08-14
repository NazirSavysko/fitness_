package com.fitness.user.internal.service;

import com.fitness.user.internal.domain.LengthUnit;
import com.fitness.user.internal.domain.WeightUnit;
import java.util.Objects;

public record SettingsPatch(
        PatchValue<String> language,
        PatchValue<String> timezone,
        PatchValue<WeightUnit> weightUnit,
        PatchValue<LengthUnit> lengthUnit,
        PatchValue<Boolean> restTimerSound,
        PatchValue<Boolean> restTimerVibrate
) {
    public SettingsPatch {
        Objects.requireNonNull(language, "language");
        Objects.requireNonNull(timezone, "timezone");
        Objects.requireNonNull(weightUnit, "weightUnit");
        Objects.requireNonNull(lengthUnit, "lengthUnit");
        Objects.requireNonNull(restTimerSound, "restTimerSound");
        Objects.requireNonNull(restTimerVibrate, "restTimerVibrate");
    }

    public static SettingsPatch empty() {
        return new SettingsPatch(
                PatchValue.absent(), PatchValue.absent(), PatchValue.absent(),
                PatchValue.absent(), PatchValue.absent(), PatchValue.absent()
        );
    }
}
