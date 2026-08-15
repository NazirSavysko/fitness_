package com.fitness.plan.internal.service;

import org.jspecify.annotations.Nullable;

/**
 * Block settings. A {@code null} rounds or rest leaves the current value alone. Giving a rest
 * inside the round to a block of two or more exercises makes it a circuit and taking it away makes
 * it a superset again, which is the only difference between the two (docs/06 §6.3).
 */
public record BlockSettingsCommand(
        @Nullable Integer rounds,
        @Nullable Integer restAfterRoundSec,
        @Nullable Integer restInsideRoundSec,
        @Nullable String note
) {
}
