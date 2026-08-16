package com.fitness.workout.internal.domain;

import java.math.BigDecimal;
import java.time.Duration;

/** Numeric limits of docs/06 §6.8, docs/07 §7.7 and docs/11 §11.3. */
public final class WorkoutLimits {

    public static final int MIN_SET_NUMBER = 1;
    public static final int MAX_SETS_PER_EXERCISE = 50;
    public static final int MIN_STEPS = 1;
    public static final int MAX_STEPS = 5;
    public static final int MIN_TECHNIQUE_STEPS = 2;
    public static final int MIN_ROUNDS = 1;
    public static final int MAX_ROUNDS = 20;
    public static final int MIN_REPS = 1;
    public static final int MAX_REPS = 200;
    public static final int MAX_REST_TAKEN_SEC = 7200;
    public static final int MAX_DURATION_SEC = 86_400;
    public static final int MAX_NAME_LENGTH = 100;
    public static final int MAX_NOTE_LENGTH = 2000;
    public static final int MAX_EXERCISE_NOTE_LENGTH = 1000;

    public static final BigDecimal MIN_WEIGHT_KG = BigDecimal.ZERO;
    public static final BigDecimal MAX_WEIGHT_KG = new BigDecimal("500");
    public static final BigDecimal MIN_RPE = BigDecimal.ONE;
    public static final BigDecimal MAX_RPE = BigDecimal.TEN;
    public static final BigDecimal MIN_DISTANCE_M = BigDecimal.ZERO;
    public static final BigDecimal MAX_DISTANCE_M = new BigDecimal("100000");

    /** docs/07 §7.7: a forgotten session must not block the next one forever. */
    public static final Duration ABANDON_AFTER = Duration.ofHours(12);

    /**
     * How far back a client may claim a session started. It may genuinely have happened offline
     * hours ago, but a week is well past anything a phone would still be holding unsent.
     */
    public static final Duration MAX_START_BACKDATE = Duration.ofDays(7);

    // The video limits of docs/11 §11.3 are not here: that document calls them system settings
    // changed without changing code, so they live in app.media and reach the service as
    // MediaProperties. The values above are structural — changing them changes what a set is.

    private WorkoutLimits() {
    }
}
