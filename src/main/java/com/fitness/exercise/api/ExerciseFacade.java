package com.fitness.exercise.api;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface ExerciseFacade {

    Optional<ExerciseSummary> findById(UUID exerciseId);

    Map<UUID, ExerciseSummary> findAllById(Collection<UUID> exerciseIds);

    boolean isUsableBy(UUID exerciseId, UUID userId);

    /**
     * How many visible exercises the common catalogue holds.
     *
     * <p>Added for the metrics page of docs/13 §13.1. A count, so nothing about anybody's personal
     * exercises can travel with it — docs/13 §13.2 puts those out of an administrator's reach.
     */
    long countCommonExercises();

    /** How many proposals for the common catalogue are waiting for a decision (docs/13 §13.1). */
    long countPendingSubmissions();
}
