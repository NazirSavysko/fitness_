package com.fitness.plan.web.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * docs/06 §6.5: in a dropset every step is lighter than the one before it. If it does not drop it
 * is not a dropset.
 */
@Documented
@Constraint(validatedBy = DescendingStepWeightsValidator.class)
@Target({ElementType.TYPE, ElementType.ANNOTATION_TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface DescendingStepWeights {

    String message() default "{fitness.validation.plan.dropset-steps}";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
