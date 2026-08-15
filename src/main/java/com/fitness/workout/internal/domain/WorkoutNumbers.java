package com.fitness.workout.internal.domain;

import java.math.BigDecimal;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/** Bounds and text checks shared by the value objects of the module. */
final class WorkoutNumbers {

    private WorkoutNumbers() {
    }

    static @Nullable BigDecimal inRange(
            @Nullable BigDecimal value, BigDecimal minimum, BigDecimal maximum, String field) {
        if (value == null) {
            return null;
        }
        if (value.compareTo(minimum) < 0 || value.compareTo(maximum) > 0) {
            throw new IllegalArgumentException(field + " must be between " + minimum + " and " + maximum);
        }
        return value;
    }

    static @Nullable Integer inRange(@Nullable Integer value, int minimum, int maximum, String field) {
        if (value == null) {
            return null;
        }
        if (value < minimum || value > maximum) {
            throw new IllegalArgumentException(field + " must be between " + minimum + " and " + maximum);
        }
        return value;
    }

    static int required(int value, int minimum, int maximum, String field) {
        if (value < minimum || value > maximum) {
            throw new IllegalArgumentException(field + " must be between " + minimum + " and " + maximum);
        }
        return value;
    }

    static String requiredText(@Nullable String value, int maximumLength, String field) {
        String candidate = Objects.requireNonNull(value, field).trim();
        if (candidate.isEmpty() || candidate.length() > maximumLength) {
            throw new IllegalArgumentException(
                    field + " must be 1 to " + maximumLength + " characters after trimming");
        }
        return candidate;
    }

    static @Nullable String optionalText(@Nullable String value, int maximumLength, String field) {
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

    static boolean sameNumber(@Nullable BigDecimal left, @Nullable BigDecimal right) {
        if (left == null || right == null) {
            return left == right;
        }
        return left.compareTo(right) == 0;
    }
}
