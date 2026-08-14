package com.fitness.user.internal.service;

import com.fitness.user.internal.domain.ActivityLevel;
import com.fitness.user.internal.domain.ExperienceLevel;
import com.fitness.user.internal.domain.FitnessGoal;
import com.fitness.user.internal.domain.Gender;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

public record ProfilePatch(
        PatchValue<String> firstName,
        PatchValue<String> lastName,
        PatchValue<LocalDate> birthDate,
        PatchValue<Gender> gender,
        PatchValue<BigDecimal> heightCm,
        PatchValue<ExperienceLevel> experienceLevel,
        PatchValue<FitnessGoal> goal,
        PatchValue<ActivityLevel> activityLevel
) {
    public ProfilePatch {
        Objects.requireNonNull(firstName, "firstName");
        Objects.requireNonNull(lastName, "lastName");
        Objects.requireNonNull(birthDate, "birthDate");
        Objects.requireNonNull(gender, "gender");
        Objects.requireNonNull(heightCm, "heightCm");
        Objects.requireNonNull(experienceLevel, "experienceLevel");
        Objects.requireNonNull(goal, "goal");
        Objects.requireNonNull(activityLevel, "activityLevel");
    }

    public static ProfilePatch empty() {
        return new ProfilePatch(
                PatchValue.absent(), PatchValue.absent(), PatchValue.absent(), PatchValue.absent(),
                PatchValue.absent(), PatchValue.absent(), PatchValue.absent(), PatchValue.absent()
        );
    }
}
