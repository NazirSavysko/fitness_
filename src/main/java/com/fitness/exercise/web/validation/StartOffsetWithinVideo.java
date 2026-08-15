package com.fitness.exercise.web.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Documented
@Constraint(validatedBy = StartOffsetWithinVideoValidator.class)
@Target({ElementType.TYPE, ElementType.ANNOTATION_TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface StartOffsetWithinVideo {

    String message() default "{fitness.validation.video-start-offset}";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
