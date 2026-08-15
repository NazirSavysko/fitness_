package com.fitness.plan.web.validation;

import com.fitness.plan.api.SetTechnique;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.math.BigDecimal;
import java.util.List;
import org.jspecify.annotations.Nullable;

public final class EqualStepWeightsValidator
        implements ConstraintValidator<EqualStepWeights, StepWeightsInput> {

    private static final String NOT_EQUAL = "{fitness.validation.plan.rest-pause-steps.not-equal}";

    @Override
    public boolean isValid(@Nullable StepWeightsInput value, ConstraintValidatorContext context) {
        if (value == null || value.technique() != SetTechnique.REST_PAUSE) {
            return true;
        }
        List<? extends StepWeightsInput.StepWeight> steps = value.steps();
        if (steps.size() < 2) {
            return true;
        }
        context.disableDefaultConstraintViolation();
        BigDecimal first = steps.getFirst().weightKg();
        boolean valid = true;
        for (int index = 1; index < steps.size(); index++) {
            if (!sameWeight(first, steps.get(index).weightKg())) {
                context.buildConstraintViolationWithTemplate(NOT_EQUAL)
                        .addPropertyNode("steps")
                        .addPropertyNode("weightKg").inIterable().atIndex(index)
                        .addConstraintViolation();
                valid = false;
            }
        }
        return valid;
    }

    private static boolean sameWeight(@Nullable BigDecimal left, @Nullable BigDecimal right) {
        if (left == null || right == null) {
            return left == right;
        }
        return left.compareTo(right) == 0;
    }
}
