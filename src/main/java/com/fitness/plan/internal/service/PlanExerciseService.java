package com.fitness.plan.internal.service;

import com.fitness.auth.api.CurrentUser;
import com.fitness.exercise.api.ExerciseSummary;
import com.fitness.plan.internal.domain.PlanBlockExercise;
import com.fitness.plan.internal.domain.PlannedSet;
import com.fitness.plan.internal.mapper.PlanTreeMapper;
import com.fitness.shared.error.ConflictException;
import com.fitness.shared.error.ErrorCode;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Exercise level operations, including the switch between the two ways of specifying sets.
 *
 * <p>Planned sets are replaced whole rather than edited one at a time: the list is short, the
 * client already holds it, and a per-set endpoint would buy nothing.
 */
@Service
@RequiredArgsConstructor
public class PlanExerciseService {

    private final PlanLookup lookup;
    private final PlanCatalogue catalogue;
    private final PlanExerciseSupport support;
    private final PlanAccessRules access;
    private final Clock clock;

    @Transactional
    public PlanExerciseView update(UUID planExerciseId, UpdatePlanExerciseCommand command) {
        PlanLookup.LocatedExercise located = editableExercise(planExerciseId);
        UUID ownerUserId = located.plan().getOwnerUserId();
        UUID exerciseId = command.replacementExerciseId() == null
                ? located.exercise().getExerciseId()
                : command.replacementExerciseId();
        PlanExerciseSupport.ResolvedExercise resolved = support.resolve(
                exerciseId, command.targets(), command.alternativeExerciseIds(), ownerUserId);
        rejectDuplicate(located, exerciseId);
        PlanErrors.run(() -> {
            located.exercise().replaceCatalogueExercise(exerciseId);
            located.exercise().retarget(resolved.targets());
            located.exercise().replaceAlternatives(command.alternativeExerciseIds());
        });
        located.plan().touch(clock.instant());
        return exerciseView(located);
    }

    @Transactional
    public void delete(UUID planExerciseId) {
        PlanLookup.LocatedExercise located = editableExercise(planExerciseId);
        located.day().removeExercise(planExerciseId);
        located.plan().touch(clock.instant());
    }

    /** docs/05 §5.6. Switching to the mode already in use is a no-op, not an error. */
    @Transactional
    public PlanExerciseView switchMode(UUID planExerciseId, boolean detailed) {
        PlanLookup.LocatedExercise located = editableExercise(planExerciseId);
        PlanBlockExercise exercise = located.exercise();
        PlanErrors.requireSwitched(PlanErrors.get(() -> detailed
                ? exercise.switchToDetailedMode(located.block().getRounds(), UUID::randomUUID)
                : exercise.switchToSimpleMode()));
        located.plan().touch(clock.instant());
        return exerciseView(located);
    }

    @Transactional
    public PlanExerciseView replaceSets(UUID planExerciseId, List<PlannedSet> sets) {
        PlanLookup.LocatedExercise located = editableExercise(planExerciseId);
        ExerciseSummary summary = catalogue.requireUsableBy(
                located.exercise().getExerciseId(), located.plan().getOwnerUserId());
        PlanErrors.run(() -> sets.forEach(set -> set.requireCompatibleWith(summary.measurementType())));
        boolean replaced = PlanErrors.get(() ->
                located.block().replaceSets(located.exercise(), sets, UUID::randomUUID));
        if (!replaced) {
            throw new ConflictException(
                    ErrorCode.PLAN_SET_COUNT_MISMATCH,
                    "Every exercise of a block performs the same number of rounds, currently "
                            + located.block().getRounds());
        }
        located.plan().touch(clock.instant());
        return exerciseView(located);
    }

    private void rejectDuplicate(PlanLookup.LocatedExercise located, UUID exerciseId) {
        boolean duplicate = located.block().exercises().stream()
                .anyMatch(other -> !other.getId().equals(located.exercise().getId())
                        && other.getExerciseId().equals(exerciseId));
        if (duplicate) {
            throw new ConflictException(
                    ErrorCode.PLAN_MERGE_DUPLICATE_EXERCISE,
                    "The same exercise cannot appear twice inside one block");
        }
    }

    private PlanLookup.LocatedExercise editableExercise(UUID planExerciseId) {
        CurrentUser user = access.requireVerifiedUser();
        PlanLookup.LocatedExercise located = lookup.requireExercise(planExerciseId);
        access.requireEditable(located.plan(), user);
        access.requireDayNotInProgress(located.day().getId());
        return located;
    }

    private PlanExerciseView exerciseView(PlanLookup.LocatedExercise located) {
        return PlanTreeMapper.toExercise(
                located.exercise(),
                located.block(),
                catalogue.summaries(PlanTreeMapper.exerciseIds(located.block())));
    }
}
