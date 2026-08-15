package com.fitness.workout.internal.service;

import java.time.Instant;
import java.time.ZoneId;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Starting a session. The identifier is the client's, generated offline before any server contact
 * (docs/07 §7.8, docs/31 item 39); the server never invents one.
 *
 * <p>{@code planDayId} absent means a free session, which is a first-class case and not a planned
 * session with a missing plan.
 */
public record StartSessionCommand(
        UUID workoutId,
        @Nullable UUID planDayId,
        @Nullable String dayName,
        Instant startedAt,
        ZoneId timezone
) {

    public StartSessionCommand {
        Objects.requireNonNull(workoutId, "workoutId");
        Objects.requireNonNull(startedAt, "startedAt");
        Objects.requireNonNull(timezone, "timezone");
    }
}
