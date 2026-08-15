package com.fitness.workout.internal.service;

import com.fitness.workout.internal.domain.RecordedSession;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * A complete session as the client holds it.
 *
 * <p>It carries everything needed to create the session from nothing, because a phone that spent
 * the whole workout underground may never have managed the start call. A submission is therefore
 * self-sufficient and repeatable rather than a delta on top of something the server is assumed to
 * already have.
 */
public record SubmitSessionCommand(
        UUID workoutId,
        @Nullable UUID planDayId,
        Instant startedAt,
        ZoneId timezone,
        RecordedSession content
) {

    public SubmitSessionCommand {
        Objects.requireNonNull(workoutId, "workoutId");
        Objects.requireNonNull(startedAt, "startedAt");
        Objects.requireNonNull(timezone, "timezone");
        Objects.requireNonNull(content, "content");
    }
}
