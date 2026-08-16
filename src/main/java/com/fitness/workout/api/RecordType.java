package com.fitness.workout.api;

/**
 * docs/08 §8.5. Working sets only, and for a multi-step set the first step contributes — the same
 * rule as estimated strength, for the same reason.
 */
public enum RecordType {

    /** The heaviest weight moved in a working set, whatever the repetitions. */
    MAX_WEIGHT,
    /** The most repetitions in one set, summed across its steps. */
    MAX_REPS,
    /** The most kilograms moved by one set, summed across its steps. */
    MAX_SET_TONNAGE,
    /** The highest {@code weight × (1 + reps / 30)} of any working set. */
    MAX_ESTIMATED_1RM,
    /** The most kilograms moved by one exercise within one session. */
    MAX_EXERCISE_TONNAGE
}
