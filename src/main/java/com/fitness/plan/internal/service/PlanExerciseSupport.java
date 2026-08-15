package com.fitness.plan.internal.service;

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

    ResolvedExercise resolve(
            UUID exerciseId,
            @Nullable ExerciseTargets requestedTargets,
            List<UUID> alternativeExerciseIds,
            UUID ownerUserId
    ) {
        ExerciseSummary summary = catalogue.requireUsableBy(exerciseId, ownerUserId);
        ExerciseTargets targets = requestedTargets == null
                ? ExerciseTargets.defaults(summary.measurementType())
                : requestedTargets;
        PlanErrors.run(() -> targets.requireCompatibleWith(summary.measurementType()));
        catalogue.requireAllUsableBy(alternativeExerciseIds, ownerUserId);
        return new ResolvedExercise(summary, targets);
    }

    static int roundsOrDefault(@Nullable Integer rounds) {
        return rounds == null ? PlanLimits.DEFAULT_ROUNDS : rounds;
    }

    /**
     * docs/05 §5.8 wants ninety seconds for an isolation exercise and a hundred and twenty for a
     * compound one. {@code ExerciseSummary} does not carry that classification and the catalogue's
     * contract is not ours to widen, so the shorter default applies to both.
     */
    static int restOrDefault(@Nullable Integer restAfterRoundSec) {
        return restAfterRoundSec == null ? PlanLimits.DEFAULT_REST_SEC : restAfterRoundSec;
    }

    record ResolvedExercise(ExerciseSummary summary, ExerciseTargets targets) {
    }
}
