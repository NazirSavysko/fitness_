package com.fitness.workout.internal.service;

import com.fitness.coaching.api.CoachingFacade;
import com.fitness.workout.spi.CoachingPort;
import java.util.Collection;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * The real answer to the questions {@code workout} has been asking a stand-in until now: who may
 * read somebody else's history, and whether there is a trainer to show a video to.
 */
@Component("workoutCoachingAdapter")
@RequiredArgsConstructor
public class CoachingAdapter implements CoachingPort {

    private final CoachingFacade coaching;

    @Override
    public boolean isActiveTrainerOf(UUID trainerId, UUID clientId) {
        return coaching.hasActiveRelation(trainerId, clientId);
    }

    @Override
    public Set<UUID> activeClientsAmong(UUID trainerId, Collection<UUID> clientIds) {
        return coaching.activeClientsAmong(trainerId, clientIds);
    }

    @Override
    public boolean hasActiveTrainer(UUID userId) {
        return coaching.hasActiveTrainer(userId);
    }
}
