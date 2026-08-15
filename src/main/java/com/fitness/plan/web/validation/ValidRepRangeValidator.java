package com.fitness.plan.web.validation;

import com.fitness.plan.internal.domain.PlanLimits;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import org.jspecify.annotations.Nullable;

public final class ValidRepRangeValidator implements ConstraintValidator<ValidRepRange, RepRangeInput> {

    private static final String OUT_OF_RANGE = "{fitness.validation.plan.rep-range.bounds}";
    private static final String INVERTED = "{fitness.validation.plan.rep-range.inverted}";
    private static final String INCOMPLETE = "{fitness.validation.plan.rep-range.incomplete}";

    @Override
    public boolean isValid(@Nullable RepRangeInput value, ConstraintValidatorContext context) {
        if (value == null) {
            return true;
        }
        Integer min = value.targetRepsMin();
        Integer max = value.targetRepsMax();
        if (min == null && max == null) {
            return true;
        }
        context.disableDefaultConstraintViolation();
        if (min == null || max == null) {
            violation(context, INCOMPLETE, min == null ? "targetRepsMin" : "targetRepsMax");
            return false;
        }
        boolean valid = true;
        if (outOfRange(min)) {
            violation(context, OUT_OF_RANGE, "targetRepsMin");
            valid = false;
        }
        if (outOfRange(max)) {
            violation(context, OUT_OF_RANGE, "targetRepsMax");
            valid = false;
        }
        if (valid && min > max) {
            violation(context, INVERTED, "targetRepsMin");
            valid = false;
        }
        return valid;
    }

    private static boolean outOfRange(int reps) {
        return reps < PlanLimits.MIN_REPS || reps > PlanLimits.MAX_REPS;
    }

    private static void violation(ConstraintValidatorContext context, String message, String property) {
        context.buildConstraintViolationWithTemplate(message)
                .addPropertyNode(property)
                .addConstraintViolation();
    }
}
