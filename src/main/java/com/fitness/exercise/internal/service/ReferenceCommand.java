package com.fitness.exercise.internal.service;

import org.jspecify.annotations.Nullable;

public record ReferenceCommand(
        String code,
        String name,
        @Nullable String bodyPart,
        int orderIndex,
        boolean active
) {
}
