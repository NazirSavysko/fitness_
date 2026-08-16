package com.fitness.workout.internal.metrics;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import org.jspecify.annotations.Nullable;

/**
 * The rounding strategy of docs/08 §8.9, in one place so the frontend can mirror it exactly.
 *
 * <ul>
 *   <li><strong>Tonnage</strong> — whole kilograms.</li>
 *   <li><strong>Estimated strength</strong> — one decimal.</li>
 *   <li><strong>Fatigue</strong> — whole percent.</li>
 * </ul>
 *
 * <p>Every rounding is {@link RoundingMode#HALF_UP}, and every intermediate value stays unrounded:
 * a percentage is computed from full-precision strengths and rounded once, at the end. Rounding
 * twice would drift from the worked example in §8.4 by a percent here and there, which is exactly
 * the sort of disagreement that makes a trainer and a client stop trusting the numbers.
 *
 * <p>All arithmetic is {@link BigDecimal}. There is no {@code double} anywhere in this package.
 */
public final class MetricRounding {

    /** Enough precision that a division never truncates before the single final rounding. */
    static final MathContext WORKING = new MathContext(16, RoundingMode.HALF_UP);

    public static final int TONNAGE_SCALE = 0;
    public static final int STRENGTH_SCALE = 1;
    public static final int FATIGUE_SCALE = 0;

    private MetricRounding() {
    }

    public static @Nullable BigDecimal tonnage(@Nullable BigDecimal value) {
        return scale(value, TONNAGE_SCALE);
    }

    public static @Nullable BigDecimal strength(@Nullable BigDecimal value) {
        return scale(value, STRENGTH_SCALE);
    }

    public static @Nullable BigDecimal fatigue(@Nullable BigDecimal value) {
        return scale(value, FATIGUE_SCALE);
    }

    private static @Nullable BigDecimal scale(@Nullable BigDecimal value, int scale) {
        return value == null ? null : value.setScale(scale, RoundingMode.HALF_UP);
    }
}
