package com.fitness.exercise.web.dto;

import com.fitness.exercise.web.validation.ValidExerciseName;
import com.fitness.shared.validation.SafeRichText;
import com.fitness.shared.validation.ValidLanguageTag;
import jakarta.validation.constraints.NotNull;
import org.jspecify.annotations.Nullable;

public record TranslationRequest(
        @NotNull @ValidLanguageTag String languageTag,
        @NotNull @ValidExerciseName String name,
        @Nullable @SafeRichText(max = 4000) String description,
        @Nullable @SafeRichText(max = 2000) String commonMistakes
) {
}
