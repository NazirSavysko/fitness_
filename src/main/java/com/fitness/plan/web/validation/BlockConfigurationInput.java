package com.fitness.plan.web.validation;

import org.jspecify.annotations.Nullable;

/** A request that configures a block. */
public interface BlockConfigurationInput {

    @Nullable Integer rounds();

    @Nullable Integer restAfterRoundSec();

    @Nullable Integer restInsideRoundSec();

    /**
     * Whether the client is asking for a circuit. A circuit is exactly a block with a rest between
     * its stations; a superset has none by definition (docs/06 §6.3).
     */
    @Nullable Boolean circuit();
}
