package com.fitness.exercise.web.dto;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record MuscleGroupResponse(
        UUID id,
        String code,
        String name,
        @Nullable String bodyPart,
        boolean active,
        int orderIndex
) {
}
