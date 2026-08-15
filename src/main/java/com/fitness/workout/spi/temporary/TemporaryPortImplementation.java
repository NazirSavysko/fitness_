package com.fitness.workout.spi.temporary;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a port implementation that exists only until the owning module is built.
 *
 * @param replacedBy the module that will provide the real implementation
 */
@Documented
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface TemporaryPortImplementation {

    String replacedBy();
}
