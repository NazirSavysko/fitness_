package com.fitness.plan.internal.domain;

import java.math.BigDecimal;

/** Every numeric limit in docs/06 §6.8, plus the builder defaults from docs/05 §5.8. */
public final class PlanLimits {

    public static final int MIN_ROUNDS = 1;
    public static final int MAX_ROUNDS = 20;
    public static final int MIN_SETS = 1;
    public static final int MAX_SETS = 20;
    public static final int MIN_STEPS = 1;
    public static final int MAX_STEPS = 5;
    public static final int MIN_TECHNIQUE_STEPS = 2;
    public static final int MIN_REPS = 1;
    public static final int MAX_REPS = 200;
    public static final int MIN_REST_SEC = 0;
    public static final int MAX_REST_SEC = 600;
    public static final int MIN_DURATION_SEC = 1;
    public static final int MAX_DURATION_SEC = 86_400;
    public static final int MIN_DURATION_WEEKS = 1;
    public static final int MAX_DURATION_WEEKS = 52;
    public static final int MAX_EXERCISES_PER_BLOCK = 6;
    public static final int MAX_EXERCISES_PER_CIRCUIT = 10;
    public static final int MIN_BLOCKS_TO_MERGE = 2;
    public static final int MAX_ALTERNATIVES = 5;
    public static final int MAX_NAME_LENGTH = 100;
    public static final int MAX_DESCRIPTION_LENGTH = 1000;
    public static final int MAX_NOTE_LENGTH = 1000;

    public static final BigDecimal MIN_WEIGHT_KG = BigDecimal.ZERO;
    public static final BigDecimal MAX_WEIGHT_KG = new BigDecimal("500");
    public static final BigDecimal MIN_PERCENT_1RM = BigDecimal.ONE;
    public static final BigDecimal MAX_PERCENT_1RM = new BigDecimal("200");
    public static final BigDecimal MIN_DISTANCE_M = BigDecimal.ZERO;
    public static final BigDecimal MAX_DISTANCE_M = new BigDecimal("100000");

    /** docs/05 §5.8: a freshly added exercise is three sets of ten with ninety seconds of rest. */
    public static final int DEFAULT_ROUNDS = 3;
    public static final int DEFAULT_REPS = 10;
    public static final int DEFAULT_REST_SEC = 90;

    /** docs/05 §5.8: a compound movement rests longer than an isolation one. */
    public static final int DEFAULT_COMPOUND_REST_SEC = 120;

    /**
     * docs/05 §5.8 tabulates repetitions but not duration, because the table was written with a
     * weights exercise in mind. A timed exercise still has to start somewhere, and a minute is the
     * value the builder has always shown.
     */
    public static final int DEFAULT_DURATION_SEC = 60;

    private PlanLimits() {
    }
}
