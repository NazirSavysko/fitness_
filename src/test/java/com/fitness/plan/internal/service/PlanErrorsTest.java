package com.fitness.plan.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitness.plan.api.BlockType;
import com.fitness.plan.internal.domain.MergeOutcome;
import com.fitness.plan.internal.domain.ModeSwitchOutcome;
import com.fitness.plan.internal.domain.SplitOutcome;
import com.fitness.shared.error.ApiException;
import com.fitness.shared.error.ErrorCode;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Each typed refusal from the domain reaches the client as its own code, never as one generic one. */
class PlanErrorsTest {

    @Test
    void everyMergeRefusalHasItsOwnCode() {
        assertCode(() -> PlanErrors.requireMerged(new MergeOutcome.TooFewBlocks(1)),
                ErrorCode.PLAN_MERGE_TOO_FEW_BLOCKS);
        assertCode(() -> PlanErrors.requireMerged(new MergeOutcome.UnknownBlock(UUID.randomUUID())),
                ErrorCode.PLAN_MERGE_BLOCK_NOT_IN_DAY);
        assertCode(() -> PlanErrors.requireMerged(new MergeOutcome.RepeatedBlock(UUID.randomUUID())),
                ErrorCode.PLAN_MERGE_BLOCK_REPEATED);
        assertCode(() -> PlanErrors.requireMerged(
                        new MergeOutcome.NotASingleBlock(UUID.randomUUID(), BlockType.SUPERSET)),
                ErrorCode.PLAN_MERGE_BLOCK_NOT_SINGLE);
        assertCode(() -> PlanErrors.requireMerged(new MergeOutcome.DuplicateExercise(UUID.randomUUID())),
                ErrorCode.PLAN_MERGE_DUPLICATE_EXERCISE);
        assertCode(() -> PlanErrors.requireMerged(new MergeOutcome.TooManyExercises(7, 6)),
                ErrorCode.PLAN_BLOCK_TOO_MANY_EXERCISES);
    }

    @Test
    void aSplitRefusalHasItsOwnCode() {
        assertCode(() -> PlanErrors.requireSplit(new SplitOutcome.NotSplittable(BlockType.SINGLE)),
                ErrorCode.PLAN_BLOCK_NOT_SPLITTABLE);
        assertThat(PlanErrors.requireSplit(new SplitOutcome.Split(java.util.List.of()))).isEmpty();
    }

    @Test
    void collapsingDifferingSetsIsRefusedWithACodeTheClientCanTurnIntoAWarning() {
        assertCode(() -> PlanErrors.requireSwitched(new ModeSwitchOutcome.SetsDiffer(2)),
                ErrorCode.PLAN_MODE_SETS_DIFFER);
        assertCode(() -> PlanErrors.requireSwitched(
                        new ModeSwitchOutcome.NotExpressibleInSimpleMode("a warm-up set")),
                ErrorCode.PLAN_MODE_NOT_EXPRESSIBLE);
    }

    @Test
    void switchingToTheModeAlreadyInUseIsNotAnError() {
        assertThatCode(() -> PlanErrors.requireSwitched(new ModeSwitchOutcome.AlreadyInRequestedMode(true)))
                .doesNotThrowAnyException();
        assertThatCode(() -> PlanErrors.requireSwitched(new ModeSwitchOutcome.SwitchedToSimple()))
                .doesNotThrowAnyException();
        assertThatCode(() -> PlanErrors.requireSwitched(new ModeSwitchOutcome.SwitchedToDetailed(3)))
                .doesNotThrowAnyException();
    }

    @Test
    void domainRefusalsBecomeTransportErrorsRatherThanServerFaults() {
        assertCode(() -> PlanErrors.run(() -> {
            throw new IllegalArgumentException("too many exercises");
        }), ErrorCode.VALIDATION_FAILED);
        assertCode(() -> PlanErrors.run(() -> {
            throw new IllegalStateException("already archived");
        }), ErrorCode.DATA_CONFLICT);
    }

    private static void assertCode(Runnable operation, ErrorCode expected) {
        assertThatThrownBy(operation::run)
                .isInstanceOfSatisfying(ApiException.class,
                        exception -> assertThat(exception.code()).isEqualTo(expected));
    }
}
