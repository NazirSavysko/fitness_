package com.fitness.plan.internal.service;

import com.fitness.exercise.api.ExerciseFacade;
import com.fitness.exercise.api.ExerciseSummary;
import com.fitness.shared.error.BadRequestException;
import com.fitness.shared.error.ErrorCode;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * The module's only door to the catalogue. Everything goes through {@link ExerciseFacade}; the
 * {@code exercise} tables are never queried from here.
 */
@Component
@RequiredArgsConstructor
class PlanCatalogue {

    private final ExerciseFacade exercises;

    Map<UUID, ExerciseSummary> summaries(Collection<UUID> exerciseIds) {
        return exercises.findAllById(exerciseIds);
    }

    /**
     * Usability is judged for the owner of the programme, not for whoever is editing it: a personal
     * exercise the client cannot see would be unreadable to them on the workout screen.
     */
    ExerciseSummary requireUsableBy(UUID exerciseId, UUID ownerUserId) {
        if (!exercises.isUsableBy(exerciseId, ownerUserId)) {
            throw new BadRequestException(
                    ErrorCode.PLAN_EXERCISE_NOT_USABLE,
                    "Exercise " + exerciseId + " is not available for this programme");
        }
        return exercises.findById(exerciseId).orElseThrow(() -> new BadRequestException(
                ErrorCode.PLAN_EXERCISE_NOT_USABLE, "Exercise " + exerciseId + " was not found"));
    }

    void requireAllUsableBy(Collection<UUID> exerciseIds, UUID ownerUserId) {
        exerciseIds.forEach(exerciseId -> requireUsableBy(exerciseId, ownerUserId));
    }
}
