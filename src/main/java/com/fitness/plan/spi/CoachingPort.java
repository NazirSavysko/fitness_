package com.fitness.plan.spi;

import java.util.UUID;

/**
 * What {@code plan} needs to know about trainer-client relations. The real implementation arrives
 * with the {@code coaching} module and replaces {@code TemporaryCoachingAdapter}; nothing else in
 * {@code plan} changes when it does.
 */
public interface CoachingPort {

    /**
     * Does this user currently have an active trainer? Determines whether they may edit their own
     * plans at all (docs/05 §5.2).
     */
    boolean hasActiveTrainer(UUID userId);

    /** Is this trainer actively coaching this client right now? */
    boolean isActiveTrainerOf(UUID trainerId, UUID clientId);
}
