package com.fitness.exercise.internal.seed;

import java.util.Objects;
import java.util.UUID;

public record SeedWriteResult(UUID exerciseId, Outcome outcome) {

    public SeedWriteResult {
        Objects.requireNonNull(exerciseId, "exerciseId");
        Objects.requireNonNull(outcome, "outcome");
    }

    public enum Outcome {
        CREATED,
        UPDATED,
        UNCHANGED
    }
}
