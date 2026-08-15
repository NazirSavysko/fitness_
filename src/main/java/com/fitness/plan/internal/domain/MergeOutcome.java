package com.fitness.plan.internal.domain;

import com.fitness.plan.api.BlockType;
import java.util.UUID;

/**
 * Why a merge succeeded or failed, typed rather than stringly, so the service can turn each reason
 * into its own error code and the client into its own message.
 */
public sealed interface MergeOutcome {

    record Merged(PlanBlock block) implements MergeOutcome {
    }

    record TooFewBlocks(int requested) implements MergeOutcome {
    }

    /** A block identifier that is not one of this day's blocks — including one from another day. */
    record UnknownBlock(UUID blockId) implements MergeOutcome {
    }

    record RepeatedBlock(UUID blockId) implements MergeOutcome {
    }

    record NotASingleBlock(UUID blockId, BlockType type) implements MergeOutcome {
    }

    record DuplicateExercise(UUID exerciseId) implements MergeOutcome {
    }

    record TooManyExercises(int requested, int limit) implements MergeOutcome {
    }
}
