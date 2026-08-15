package com.fitness.plan.internal.domain;

import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;

/** Numeric bounds checks shared by the value objects of the module. */
final class Ranges {

    private Ranges() {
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
}
