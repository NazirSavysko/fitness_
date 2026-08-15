package com.fitness.plan.web.validation;

import org.jspecify.annotations.Nullable;

/** A request that carries a repetition target. */
public interface RepRangeInput {

    @Nullable Integer targetRepsMin();

    @Nullable Integer targetRepsMax();
}
