package com.fitness.exercise.internal.service;

import org.jspecify.annotations.Nullable;

public record TranslationCommand(
        String languageTag,
        String name,
        @Nullable String description,
        @Nullable String commonMistakes
) {
}
