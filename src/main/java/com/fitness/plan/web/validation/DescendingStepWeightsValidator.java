package com.fitness.plan.web.validation;

import com.fitness.plan.api.SetTechnique;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.math.BigDecimal;
import java.util.List;
import org.jspecify.annotations.Nullable;

public final class DescendingStepWeightsValidator
        implements ConstraintValidator<DescendingStepWeights, StepWeightsInput> {

    private static final String NOT_DESCENDING = "{fitness.validation.plan.dropset-steps.not-descending}";
    private static final String MISSING_WEIGHT = "{fitness.validation.plan.dropset-steps.missing-weight}";

    @Override
    public boolean isValid(@Nullable StepWeightsInput value, ConstraintValidatorContext context) {
        if (value == null || value.technique() != SetTechnique.DROPSET) {
            return true;
        }
        List<? extends StepWeightsInput.StepWeight> steps = value.steps();
        if (steps.size() < 2) {
            return true;
        }
        context.disableDefaultConstraintViolation();
        boolean valid = true;
        for (int index = 1; index < steps.size(); index++) {
            BigDecimal previous = steps.get(index - 1).weightKg();
            BigDecimal current = steps.get(index).weightKg();
            if (previous == null || current == null) {
                violation(context, MISSING_WEIGHT, index);
                valid = false;
            } else if (current.compareTo(previous) >= 0) {
                violation(context, NOT_DESCENDING, index);
                valid = false;
            }
        }
        return valid;
    }

    private static void violation(ConstraintValidatorContext context, String message, int stepIndex) {
        context.buildConstraintViolationWithTemplate(message)
                .addPropertyNode("steps")
                .addPropertyNode("weightKg").inIterable().atIndex(stepIndex)
                .addConstraintViolation();
    }
}
