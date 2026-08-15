package com.fitness.workout.spi;

import java.util.UUID;

/**
 * What {@code workout} needs to know about trainer-client relations: who may read somebody else's
 * history, and whether a person is allowed to film themselves at all (docs/11 §11.2).
 *
 * <p>Nothing is cached here. docs/02 §2.4 puts the cache in {@code coaching}, which is the only
 * module that knows when to drop it.
 */
public interface CoachingPort {

    /** Is this trainer actively coaching this client right now? */
    boolean isActiveTrainerOf(UUID trainerId, UUID clientId);

    /**
     * Does this person currently have an active trainer? A video exists only so that a trainer can
     * check technique, so without one there is nobody to show it to and no upload (docs/11 §11.2).
     */
    boolean hasActiveTrainer(UUID userId);
}
