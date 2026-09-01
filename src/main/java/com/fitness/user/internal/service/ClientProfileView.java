package com.fitness.user.internal.service;

import com.fitness.user.internal.domain.ExperienceLevel;
import com.fitness.user.internal.domain.FitnessGoal;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * What a trainer sees of a client (docs/09 §9.4 step 2).
 *
 * <p>A <strong>separate record</strong>, not {@link ProfileView} with fields blanked out. docs/49 §6
 * is blunt about why: reuse the owner's record and the day somebody adds a field to it, the trainer
 * starts receiving it. docs/02 §2.3 keeps the address, the settings and the active logins away from
 * the trainer, and none of them has anywhere to go here.
 *
 * <p>Age rather than date of birth, for the same reason: the screen shows an age, and a birth date
 * is a piece of identity documentation the trainer has no use for.
 *
 * @param weightTrendKg the change over the recent measurements — positive when the weight is going
 *                      up. Null when there is nothing to compare against
 */
public record ClientProfileView(
        UUID clientId,
        @Nullable String displayName,
        @Nullable Integer age,
        @Nullable BigDecimal heightCm,
        @Nullable BigDecimal currentWeightKg,
        @Nullable Instant currentWeightMeasuredAt,
        @Nullable BigDecimal weightTrendKg,
        @Nullable FitnessGoal goal,
        @Nullable ExperienceLevel experienceLevel,
        @Nullable UUID photoMediaId
) {
}
