package com.fitness.plan.web.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** docs/06 §6.8: repetitions run from 1 to 200, and the lower bound cannot exceed the upper. */
@Documented
@Constraint(validatedBy = ValidRepRangeValidator.class)
@Target({ElementType.TYPE, ElementType.ANNOTATION_TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidRepRange {

    String message() default "{fitness.validation.plan.rep-range}";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
