package com.fitness.plan.internal.domain;

import java.util.Objects;
import org.jspecify.annotations.Nullable;

/** Trimming and length checks that every text field of the module shares. */
final class PlanText {

    private PlanText() {
    }

    static String required(@Nullable String value, int maximumLength, String field) {
        String candidate = Objects.requireNonNull(value, field).trim();
        if (candidate.isEmpty() || candidate.length() > maximumLength) {
            throw new IllegalArgumentException(
                    field + " must be 1 to " + maximumLength + " characters after trimming");
        }
        return candidate;
    }

    static @Nullable String optional(@Nullable String value, int maximumLength, String field) {
        if (value == null) {
            return null;
        }
        String candidate = value.trim();
        if (candidate.isEmpty()) {
            return null;
        }
        if (candidate.length() > maximumLength) {
            throw new IllegalArgumentException(field + " must be at most " + maximumLength + " characters");
        }
        return candidate;
    }
}
