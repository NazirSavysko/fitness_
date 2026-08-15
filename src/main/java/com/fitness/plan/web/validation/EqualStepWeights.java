package com.fitness.plan.web.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** docs/06 §6.5: in a rest-pause the weight stays the same. If it drops it is a dropset. */
@Documented
@Constraint(validatedBy = EqualStepWeightsValidator.class)
@Target({ElementType.TYPE, ElementType.ANNOTATION_TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface EqualStepWeights {

    String message() default "{fitness.validation.plan.rest-pause-steps}";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
