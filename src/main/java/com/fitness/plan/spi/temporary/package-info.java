/**
 * Stand-ins for modules that do not exist yet.
 *
 * <p>Everything in this package is deleted when {@code coaching} and {@code workout} arrive. Each
 * class carries {@link com.fitness.plan.spi.temporary.TemporaryPortImplementation}, and a test
 * asserts that these are the only implementations of the ports in the application, so a real
 * adapter cannot be added silently alongside a stand-in.
 */
@NullMarked
package com.fitness.plan.spi.temporary;

import org.jspecify.annotations.NullMarked;
