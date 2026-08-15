package com.fitness.plan.web.validation;

import java.math.BigDecimal;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** A request that plans targets for a catalogue exercise. */
public interface MeasurementTargetsInput extends RepRangeInput {

    /** The catalogue exercise the targets belong to, or {@code null} when it is not being changed. */
    @Nullable UUID exerciseId();

    @Nullable BigDecimal targetWeightKg();

    @Nullable BigDecimal targetPercentOfOneRepMax();

    @Nullable Integer targetDurationSec();

    @Nullable BigDecimal targetDistanceM();
}
