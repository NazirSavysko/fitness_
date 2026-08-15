package com.fitness.exercise.internal.service;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record ReferenceView(
        UUID id,
        String code,
        String name,
        @Nullable String bodyPart,
        boolean active,
        int orderIndex
) {
}
