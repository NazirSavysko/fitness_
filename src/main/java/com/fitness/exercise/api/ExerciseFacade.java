package com.fitness.exercise.api;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface ExerciseFacade {

    Optional<ExerciseSummary> findById(UUID exerciseId);

    Map<UUID, ExerciseSummary> findAllById(Collection<UUID> exerciseIds);

    boolean isUsableBy(UUID exerciseId, UUID userId);
}
