package com.fitness.plan.internal.domain;

import java.util.UUID;

/** A child whose position among its siblings is contiguous from zero after every mutation. */
interface OrderedChild {

    UUID getId();

    void assignOrderIndex(int orderIndex);
}
