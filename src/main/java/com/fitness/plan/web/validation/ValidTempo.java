package com.fitness.plan.web.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** docs/05 §5.6: lowering, pause, lifting, pause — four digits, as in {@code 3-1-1-0}. */
@Documented
@Constraint(validatedBy = ValidTempoValidator.class)
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER, ElementType.ANNOTATION_TYPE,
        ElementType.TYPE_USE})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidTempo {

    String message() default "{fitness.validation.plan.tempo}";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
