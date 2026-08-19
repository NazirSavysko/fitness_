package com.fitness.chat.internal.domain;

/**
 * What a message points at, if anything (docs/23 §23.6).
 *
 * <p>Every {@code switch} over this in the codebase is exhaustive and has no {@code default}, so
 * adding a fourth kind here fails the compile at each place that has to decide what to do about it
 * — which is the point of the enum being ours.
 */
public enum ReferenceType {

    NONE,
    WORKOUT,
    EXERCISE
}
