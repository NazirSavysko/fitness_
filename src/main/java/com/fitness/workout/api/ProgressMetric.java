package com.fitness.workout.api;

/** Which line the progress chart of one exercise draws (docs/08 §8.7). */
public enum ProgressMetric {

    /** The heaviest opening weight of any working set that day. */
    WEIGHT,
    /** Everything moved on that exercise that day. */
    TONNAGE,
    /** The best {@code weight × (1 + reps / 30)} of the day. */
    ESTIMATED_1RM
}
