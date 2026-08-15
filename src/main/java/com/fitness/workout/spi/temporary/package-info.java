/**
 * Stand-ins for modules that do not exist yet.
 *
 * <p>Everything here is deleted when {@code coaching} and {@code media} arrive. Each class carries
 * {@link com.fitness.workout.spi.temporary.TemporaryPortImplementation}, and a test asserts that
 * these are the only implementations of their ports, so a real adapter cannot quietly appear beside
 * a stand-in instead of replacing it.
 */
@NullMarked
package com.fitness.workout.spi.temporary;

import org.jspecify.annotations.NullMarked;
