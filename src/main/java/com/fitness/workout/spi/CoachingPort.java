package com.fitness.workout.spi;

import java.util.Collection;
import java.util.Set;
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
     * The same question for a list of people at once, answered in one query.
     *
     * <p>The bulk activity endpoint of docs/09 §9.4 is handed up to two hundred identifiers. Asking
     * the single-client form two hundred times would be two hundred statements, which is the fan-out
     * docs/49 §7 item 7 forbids — and it would be invisible, because each call on its own looks
     * correct.
     *
     * <p>Answers with the identifiers that say yes. The ones left out are dropped without being
     * named, because naming them would tell the caller which identifiers belong to real people.
     */
    Set<UUID> activeClientsAmong(UUID trainerId, Collection<UUID> clientIds);

    /**
     * Does this person currently have an active trainer? A video exists only so that a trainer can
     * check technique, so without one there is nobody to show it to and no upload (docs/11 §11.2).
     */
    boolean hasActiveTrainer(UUID userId);
}
