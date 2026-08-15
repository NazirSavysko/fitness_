package com.fitness.exercise.internal.seed;

import org.jspecify.annotations.Nullable;

public record SeedImportProblem(
        int rowNumber,
        @Nullable String externalId,
        String field,
        @Nullable String rejectedValue,
        String message
) {
}
