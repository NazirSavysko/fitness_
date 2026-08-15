package com.fitness.plan.web.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * docs/06 §6.3 and §6.8: the rest inside a round is zero for a superset and has to be set for a
 * circuit, and a block runs between one and twenty rounds.
 */
@Documented
@Constraint(validatedBy = ConsistentBlockConfigurationValidator.class)
@Target({ElementType.TYPE, ElementType.ANNOTATION_TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface ConsistentBlockConfiguration {

    String message() default "{fitness.validation.plan.block-configuration}";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
