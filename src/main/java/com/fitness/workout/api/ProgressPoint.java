package com.fitness.workout.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/** One day on the progress chart of a single exercise (docs/08 §8.7). */
public record ProgressPoint(LocalDate date, BigDecimal value) {

    public ProgressPoint {
        Objects.requireNonNull(date, "date");
        Objects.requireNonNull(value, "value");
    }
}
