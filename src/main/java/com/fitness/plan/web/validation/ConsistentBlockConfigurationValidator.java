package com.fitness.plan.web.validation;

import com.fitness.plan.internal.domain.PlanLimits;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import org.jspecify.annotations.Nullable;

public final class ConsistentBlockConfigurationValidator
        implements ConstraintValidator<ConsistentBlockConfiguration, BlockConfigurationInput> {

    private static final String ROUNDS_RANGE = "{fitness.validation.plan.block-configuration.rounds}";
    private static final String REST_RANGE = "{fitness.validation.plan.block-configuration.rest}";
    private static final String CIRCUIT_NEEDS_REST =
            "{fitness.validation.plan.block-configuration.circuit-needs-rest}";
    private static final String SUPERSET_HAS_NO_REST =
            "{fitness.validation.plan.block-configuration.superset-has-no-rest}";

    @Override
    public boolean isValid(@Nullable BlockConfigurationInput value, ConstraintValidatorContext context) {
        if (value == null) {
            return true;
        }
        context.disableDefaultConstraintViolation();
        boolean valid = true;

        Integer rounds = value.rounds();
        if (rounds != null && (rounds < PlanLimits.MIN_ROUNDS || rounds > PlanLimits.MAX_ROUNDS)) {
            violation(context, ROUNDS_RANGE, "rounds");
            valid = false;
        }
        if (outOfRestRange(value.restAfterRoundSec())) {
            violation(context, REST_RANGE, "restAfterRoundSec");
            valid = false;
        }
        if (outOfRestRange(value.restInsideRoundSec())) {
            violation(context, REST_RANGE, "restInsideRoundSec");
            valid = false;
        }

        Boolean circuit = value.circuit();
        Integer restInside = value.restInsideRoundSec();
        if (Boolean.TRUE.equals(circuit) && (restInside == null || restInside <= 0)) {
            violation(context, CIRCUIT_NEEDS_REST, "restInsideRoundSec");
            valid = false;
        }
        if (Boolean.FALSE.equals(circuit) && restInside != null && restInside > 0) {
            violation(context, SUPERSET_HAS_NO_REST, "restInsideRoundSec");
            valid = false;
        }
        return valid;
    }

    private static boolean outOfRestRange(@Nullable Integer rest) {
        return rest != null && (rest < PlanLimits.MIN_REST_SEC || rest > PlanLimits.MAX_REST_SEC);
    }

    private static void violation(ConstraintValidatorContext context, String message, String property) {
        context.buildConstraintViolationWithTemplate(message)
                .addPropertyNode(property)
                .addConstraintViolation();
    }
}
