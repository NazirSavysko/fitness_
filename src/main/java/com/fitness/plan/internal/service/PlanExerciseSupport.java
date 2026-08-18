package com.fitness.plan.internal.service;

import com.fitness.exercise.api.ExerciseCharacter;
import com.fitness.exercise.api.ExerciseSummary;
import com.fitness.plan.internal.domain.ExerciseTargets;
import com.fitness.plan.internal.domain.PlanLimits;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/** Resolving a catalogue exercise and the parameters planned for it, shared by day and block. */
@Component
@RequiredArgsConstructor
class PlanExerciseSupport {

    private final PlanCatalogue catalogue;

    /**
     * docs/05 §5.8: the defaults are substituted here, on the server, because they are a rule about
     * how a programme is built and not a detail of one screen. A request that names nothing but the
     * exercise is the builder's ordinary case, not an error.
     */
    ResolvedExercise resolve(
            UUID exerciseId,
            @Nullable ExerciseTargets requestedTargets,
            List<UUID> alternativeExerciseIds,
            UUID ownerUserId
    ) {
        ExerciseSummary summary = catalogue.requireUsableBy(exerciseId, ownerUserId);
        ExerciseTargets targets = requestedTargets == null
                ? ExerciseTargets.defaults(summary.measurementType(), summary.character())
                : requestedTargets.withDefaultsFor(summary.measurementType(), summary.character());
        PlanErrors.run(() -> targets.requireCompatibleWith(summary.measurementType()));
        catalogue.requireAllUsableBy(alternativeExerciseIds, ownerUserId);
        return new ResolvedExercise(summary, targets);
    }

    static int roundsOrDefault(@Nullable Integer rounds) {
        return rounds == null ? PlanLimits.DEFAULT_ROUNDS : rounds;
    }

    /**
     * docs/05 §5.8 wants ninety seconds after an isolation exercise and a hundred and twenty after a
     * compound one. {@code ExerciseSummary} carries that classification now, so the round interval
     * of a block follows the same rule as the rest interval between sets.
     */
    static int restOrDefault(@Nullable Integer restAfterRoundSec, @Nullable ExerciseCharacter character) {
        return restAfterRoundSec == null ? ExerciseTargets.defaultRestSec(character) : restAfterRoundSec;
    }

    record ResolvedExercise(ExerciseSummary summary, ExerciseTargets targets) {
    }
}
