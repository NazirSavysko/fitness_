package com.fitness.plan.internal.service;

import com.fitness.plan.internal.domain.MergeOutcome;
import com.fitness.plan.internal.domain.ModeSwitchOutcome;
import com.fitness.plan.internal.domain.SplitOutcome;
import com.fitness.shared.error.BadRequestException;
import com.fitness.shared.error.ConflictException;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.NotFoundException;
import java.util.function.Supplier;

/**
 * Turns domain refusals into transport errors.
 *
 * <p>The sealed outcomes are matched exhaustively, so a new failure reason cannot be added in the
 * domain without a decision about the code the client receives.
 */
final class PlanErrors {

    private PlanErrors() {
    }

    static void run(Runnable operation) {
        get(() -> {
            operation.run();
            return null;
        });
    }

    static <T> T get(Supplier<T> operation) {
        try {
            return operation.get();
        } catch (IllegalArgumentException exception) {
            throw new BadRequestException(ErrorCode.VALIDATION_FAILED, message(exception));
        } catch (IllegalStateException exception) {
            throw new ConflictException(ErrorCode.DATA_CONFLICT, message(exception));
        }
    }

    static com.fitness.plan.internal.domain.PlanBlock requireMerged(MergeOutcome outcome) {
        return switch (outcome) {
            case MergeOutcome.Merged merged -> merged.block();
            case MergeOutcome.TooFewBlocks(int requested) -> throw new BadRequestException(
                    ErrorCode.PLAN_MERGE_TOO_FEW_BLOCKS,
                    "Merging needs at least two blocks, " + requested + " were given");
            case MergeOutcome.UnknownBlock(var blockId) -> throw new BadRequestException(
                    ErrorCode.PLAN_MERGE_BLOCK_NOT_IN_DAY,
                    "Block " + blockId + " does not belong to this training day");
            case MergeOutcome.RepeatedBlock(var blockId) -> throw new BadRequestException(
                    ErrorCode.PLAN_MERGE_BLOCK_REPEATED,
                    "Block " + blockId + " was listed twice");
            case MergeOutcome.NotASingleBlock(var blockId, var type) -> throw new BadRequestException(
                    ErrorCode.PLAN_MERGE_BLOCK_NOT_SINGLE,
                    "Block " + blockId + " is a " + type + " and has to be split first");
            case MergeOutcome.DuplicateExercise(var exerciseId) -> throw new BadRequestException(
                    ErrorCode.PLAN_MERGE_DUPLICATE_EXERCISE,
                    "Exercise " + exerciseId + " would appear twice inside the merged block");
            case MergeOutcome.TooManyExercises(int requested, int limit) -> throw new BadRequestException(
                    ErrorCode.PLAN_BLOCK_TOO_MANY_EXERCISES,
                    "A merged block holds at most " + limit + " exercises, " + requested + " were given");
        };
    }

    static java.util.List<com.fitness.plan.internal.domain.PlanBlock> requireSplit(SplitOutcome outcome) {
        return switch (outcome) {
            case SplitOutcome.Split split -> split.blocks();
            case SplitOutcome.NotSplittable(var type) -> throw new BadRequestException(
                    ErrorCode.PLAN_BLOCK_NOT_SPLITTABLE,
                    "A " + type + " block holds one exercise and cannot be split");
        };
    }

    static void requireSwitched(ModeSwitchOutcome outcome) {
        switch (outcome) {
            case ModeSwitchOutcome.SwitchedToDetailed ignored -> {
                // Nothing further to report: the sets now exist as rows.
            }
            case ModeSwitchOutcome.SwitchedToSimple ignored -> {
                // Nothing further to report: the rows are gone and the parameters carry the plan.
            }
            case ModeSwitchOutcome.AlreadyInRequestedMode ignored -> {
                // Switching to the current mode is a no-op rather than an error.
            }
            case ModeSwitchOutcome.SetsDiffer(int index) -> throw new ConflictException(
                    ErrorCode.PLAN_MODE_SETS_DIFFER,
                    "Set " + (index + 1) + " differs from the first one, so simple mode would lose the difference");
            case ModeSwitchOutcome.NotExpressibleInSimpleMode(String reason) -> throw new ConflictException(
                    ErrorCode.PLAN_MODE_NOT_EXPRESSIBLE,
                    "These sets cannot be described in simple mode: " + reason);
        }
    }

    static NotFoundException planNotFound() {
        return new NotFoundException(ErrorCode.PLAN_NOT_FOUND, "The programme was not found");
    }

    static NotFoundException dayNotFound() {
        return new NotFoundException(ErrorCode.PLAN_DAY_NOT_FOUND, "The training day was not found");
    }

    static NotFoundException blockNotFound() {
        return new NotFoundException(ErrorCode.PLAN_BLOCK_NOT_FOUND, "The block was not found");
    }

    static NotFoundException exerciseNotFound() {
        return new NotFoundException(ErrorCode.PLAN_EXERCISE_NOT_FOUND, "The planned exercise was not found");
    }

    static BadRequestException orderMismatch() {
        return new BadRequestException(
                ErrorCode.PLAN_ORDER_MISMATCH,
                "A reorder request must list exactly the current children, once each");
    }

    private static String message(RuntimeException exception) {
        String detail = exception.getMessage();
        return detail == null || detail.isBlank() ? "The request was rejected" : detail;
    }
}
