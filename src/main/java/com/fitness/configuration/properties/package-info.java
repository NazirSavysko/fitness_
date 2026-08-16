/**
 * Typed configuration shared by the whole application.
 *
 * <p>Every setting reaches the code through one of these records. {@code System.getenv} is a defect
 * (docs/28 §28.4): a value read straight from the environment is untyped, unvalidated, and invisible
 * to anybody reading the class that depends on it.
 */
@NullMarked
package com.fitness.configuration.properties;

import org.jspecify.annotations.NullMarked;
