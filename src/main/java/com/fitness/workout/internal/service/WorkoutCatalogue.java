package com.fitness.workout.internal.service;

import com.fitness.exercise.api.ExerciseFacade;
import com.fitness.exercise.api.ExerciseSummary;
import com.fitness.shared.error.BadRequestException;
import com.fitness.shared.error.ErrorCode;
import com.fitness.workout.internal.domain.ExerciseIdentity;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * The module's only door to the catalogue.
 *
 * <p>An identity is looked up once, the first time a session mentions an exercise, and then frozen
 * into the record. A session that already knows an exercise keeps the name it was recorded with, so
 * a rename in the catalogue cannot travel backwards into history.
 */
@Component
@RequiredArgsConstructor
class WorkoutCatalogue {

    private final ExerciseFacade exercises;

    /**
     * @param frozen identities the session already holds, which always win
     */
    ExerciseIdentity.Resolver resolver(Collection<UUID> exerciseIds, Map<UUID, ExerciseIdentity> frozen) {
        Map<UUID, ExerciseSummary> catalogue = exercises.findAllById(exerciseIds);
        return exerciseId -> {
            ExerciseIdentity known = frozen.get(exerciseId);
            if (known != null) {
                return known;
            }
            ExerciseSummary summary = catalogue.get(exerciseId);
            if (summary == null) {
                throw new BadRequestException(
                        ErrorCode.INVALID_EXERCISE_REFERENCE,
                        "Exercise " + exerciseId + " is not in the catalogue");
            }
            return new ExerciseIdentity(summary.name(), summary.measurementType());
        };
    }
}
