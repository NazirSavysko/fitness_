package com.fitness.exercise.internal.seed;

import java.time.Duration;

public record ExerciseSeedReport(
        long rowsRead,
        long created,
        long updated,
        long unchanged,
        long imagesImported,
        long importedRowCount,
        Duration duration
) {
}
