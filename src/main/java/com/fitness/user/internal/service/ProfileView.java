package com.fitness.user.internal.service;

import com.fitness.user.internal.domain.ActivityLevel;
import com.fitness.user.internal.domain.ExperienceLevel;
import com.fitness.user.internal.domain.FitnessGoal;
import com.fitness.user.internal.domain.Gender;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record ProfileView(
        UUID userId,
        @Nullable String firstName,
        @Nullable String lastName,
        @Nullable LocalDate birthDate,
        Gender gender,
        @Nullable BigDecimal heightCm,
        @Nullable ExperienceLevel experienceLevel,
        @Nullable FitnessGoal goal,
        @Nullable ActivityLevel activityLevel,
        @Nullable UUID photoMediaId,
        Instant createdAt,
        Instant updatedAt,
        long version
) {
}
