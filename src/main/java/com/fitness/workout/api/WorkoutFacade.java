package com.fitness.workout.api;

import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Everything another module may ask of {@code workout}.
 *
 * <p><strong>{@code plan} must never call this.</strong> docs/05 §5.8 wants the builder to prefill
 * weights from history, but {@code plan} sits below {@code workout} in the dependency order of
 * docs/20 §20.3 and that call would invert it. The client asks both modules and combines the two
 * answers itself.
 */
public interface WorkoutFacade {

    /** Empty when the session does not exist or the requester may not read it. */
    Optional<WorkoutSummary> findById(UUID workoutId, UUID requesterId);

    Optional<UUID> findInProgressSessionId(UUID userId);

    /** One query however many exercises are asked about. Exercises never trained are absent. */
    Map<UUID, LastPerformance> lastPerformance(UUID userId, Collection<UUID> exerciseIds);

    /**
     * How many recorded sessions this person has.
     *
     * <p>Added for the account card of docs/13 §13.1, and deliberately a number. docs/13 §13.2
     * forbids an administrator from seeing fitness data, so the only shape this answer may have is
     * one that cannot carry any: a list would be the leak, a count cannot be.
     */
    long countWorkoutsOf(UUID userId);

    /**
     * How many recorded sessions the installation holds, since a moment or in total.
     *
     * @param since only sessions started at or after this, or {@code null} for all of them
     */
    long countWorkouts(@Nullable Instant since);
}
