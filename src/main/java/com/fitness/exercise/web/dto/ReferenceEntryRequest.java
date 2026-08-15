package com.fitness.exercise.web.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

public record ReferenceEntryRequest(
        @NotBlank @Size(max = 50) String code,
        @NotBlank @Size(max = 120) String name,
        @Nullable @Size(max = 80) String bodyPart,
        @Min(0) @Max(10_000) int orderIndex,
        @NotNull Boolean active
) {
}
