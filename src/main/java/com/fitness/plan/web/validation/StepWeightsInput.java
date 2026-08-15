package com.fitness.plan.web.validation;

import com.fitness.plan.api.SetTechnique;
import java.math.BigDecimal;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** A planned set together with the weights of its steps. */
public interface StepWeightsInput {

    @Nullable SetTechnique technique();

    List<? extends StepWeight> steps();

    /** One step, seen only as the weight it plans. */
    interface StepWeight {

        @Nullable BigDecimal weightKg();
    }
}
