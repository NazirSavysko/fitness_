package com.fitness.plan.internal.domain;

import com.fitness.plan.api.BlockType;
import java.util.List;

/** Why a split succeeded or failed. */
public sealed interface SplitOutcome {

    record Split(List<PlanBlock> blocks) implements SplitOutcome {

        public Split {
            blocks = List.copyOf(blocks);
        }
    }

    record NotSplittable(BlockType type) implements SplitOutcome {
    }
}
