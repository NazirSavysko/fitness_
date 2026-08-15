package com.fitness.workout.api;

/**
 * docs/14 §14.4. From {@code COMPLETED}, {@code ABANDONED} and {@code CANCELLED} there is no way
 * out: a finished session is immutable in version 1 (docs/31 item 41).
 */
public enum WorkoutStatus {

    IN_PROGRESS,
    COMPLETED,
    /** Automatically closed twelve hours after it started. Keeps its sets and its metrics. */
    ABANDONED,
    /**
     * Discarded by the person who started it. docs/14 §14.4 says such a session is not kept and is
     * shown nowhere; the row survives only so that a resubmission from an offline client cannot
     * bring it back to life.
     */
    CANCELLED;

    public boolean open() {
        return this == IN_PROGRESS;
    }

    /** Whether the session is over and its contents may never change again. */
    public boolean sealed() {
        return switch (this) {
            case IN_PROGRESS -> false;
            case COMPLETED, ABANDONED, CANCELLED -> true;
        };
    }

    /** Whether the session is shown to its owner and counted in history. */
    public boolean visible() {
        return switch (this) {
            case IN_PROGRESS, COMPLETED, ABANDONED -> true;
            case CANCELLED -> false;
        };
    }
}
