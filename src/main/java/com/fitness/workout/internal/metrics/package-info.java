/**
 * The metric arithmetic of docs/08, deliberately free of Spring, JPA and every other framework.
 *
 * <p>The same formulas run in the browser so a person sees their numbers the instant they mark a
 * set. Two implementations of the same arithmetic drift unless something holds them together, so
 * this package takes records in and records out, is driven by a shared vector file, and can be
 * ported without dragging anything else along.
 */
@NullMarked
package com.fitness.workout.internal.metrics;

import org.jspecify.annotations.NullMarked;
