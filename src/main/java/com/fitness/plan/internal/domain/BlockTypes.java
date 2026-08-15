package com.fitness.plan.internal.domain;

import com.fitness.plan.api.BlockType;

/**
 * The automatic type transitions of docs/06 §6.3. They live here, in the domain, so that they hold
 * no matter which request path reached the block.
 *
 * <p>Every switch is exhaustive with no {@code default} branch: adding a block type has to break
 * the build rather than fall through to a guess.
 */
public final class BlockTypes {

    private BlockTypes() {
    }

    /**
     * The type a block must have once it holds {@code exerciseCount} exercises. A circuit stays a
     * circuit — its distinguishing feature is the rest inside the round, not the exercise count —
     * until it is reduced to a single exercise, at which point it is an ordinary block.
     */
    public static BlockType forExerciseCount(BlockType current, int exerciseCount) {
        return switch (current) {
            case SINGLE, SUPERSET, TRISET, GIANT_SET -> bySize(exerciseCount);
            case CIRCUIT -> exerciseCount <= 1 ? BlockType.SINGLE : BlockType.CIRCUIT;
        };
    }

    /** The type a fresh merge produces: 2 exercises is a superset, 3 a triset, 4 or more a giant set. */
    public static BlockType bySize(int exerciseCount) {
        if (exerciseCount <= 1) {
            return BlockType.SINGLE;
        }
        return switch (exerciseCount) {
            case 2 -> BlockType.SUPERSET;
            case 3 -> BlockType.TRISET;
            default -> BlockType.GIANT_SET;
        };
    }

    public static int maximumExercises(BlockType type) {
        return switch (type) {
            case SINGLE, SUPERSET, TRISET, GIANT_SET -> PlanLimits.MAX_EXERCISES_PER_BLOCK;
            case CIRCUIT -> PlanLimits.MAX_EXERCISES_PER_CIRCUIT;
        };
    }

    /** docs/06 §6.3: only a circuit has a rest between its stations; a superset has none by definition. */
    public static boolean allowsRestInsideRound(BlockType type) {
        return switch (type) {
            case SINGLE, SUPERSET, TRISET, GIANT_SET -> false;
            case CIRCUIT -> true;
        };
    }

    /** A block that can be split back into single blocks holds more than one exercise. */
    public static boolean splittable(BlockType type) {
        return switch (type) {
            case SINGLE -> false;
            case SUPERSET, TRISET, GIANT_SET, CIRCUIT -> true;
        };
    }
}
