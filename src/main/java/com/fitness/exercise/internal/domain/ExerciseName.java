package com.fitness.exercise.internal.domain;

import java.util.Objects;

public record ExerciseName(String value) {

    public ExerciseName {
        Objects.requireNonNull(value, "value");
        String candidate = value.trim();
        if (candidate.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Exercise name must not contain control characters");
        }
        candidate = candidate.replaceAll("\\s+", " ");
        if (candidate.length() < 2 || candidate.length() > 120) {
            throw new IllegalArgumentException("Exercise name must contain between 2 and 120 characters");
        }
        value = candidate;
    }
}
