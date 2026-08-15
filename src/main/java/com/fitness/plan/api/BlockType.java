package com.fitness.plan.api;

/**
 * One type with a varying number of exercises, never a class hierarchy (docs/06 §6.3,
 * docs/31 item 27). {@code SINGLE} is an ordinary exercise: a block that happens to hold one.
 */
public enum BlockType {
    SINGLE,
    SUPERSET,
    TRISET,
    GIANT_SET,
    CIRCUIT
}
