package com.fitness.plan.web.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * docs/05 §5.10: the measurement type of the exercise decides which targets exist. A weight for a
 * timed exercise is refused, and so is a distance for one measured in repetitions.
 */
@Documented
@Constraint(validatedBy = MeasurementCompatibleTargetsValidator.class)
@Target({ElementType.TYPE, ElementType.ANNOTATION_TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface MeasurementCompatibleTargets {

    String message() default "{fitness.validation.plan.measurement-targets}";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
