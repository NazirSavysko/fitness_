package com.fitness.plan.internal.service;

import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Rounds and rest default to those of the first block in the list. */
public record MergeBlocksCommand(
        List<UUID> blockIds,
        @Nullable Integer rounds,
        @Nullable Integer restAfterRoundSec
) {

    public MergeBlocksCommand {
        blockIds = List.copyOf(blockIds);
    }
}
