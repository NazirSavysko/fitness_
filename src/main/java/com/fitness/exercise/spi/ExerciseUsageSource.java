package com.fitness.exercise.spi;

/**
 * Where an exercise is in use. Named rather than counted, so that a refused deletion can say which
 * kind of thing is holding on to the exercise instead of reporting a bare conflict.
 */
public enum ExerciseUsageSource {

    /** The exercise appears in a recorded session; deleting it would make history unreadable. */
    RECORDED_SESSION,

    /** The exercise is planned in a programme, as the movement itself or as an alternative. */
    TRAINING_PROGRAMME
}
