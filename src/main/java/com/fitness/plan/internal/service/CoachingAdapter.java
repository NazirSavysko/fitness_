package com.fitness.plan.internal.service;

import com.fitness.coaching.api.CoachingFacade;
import com.fitness.plan.spi.CoachingPort;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * The real answer to the question {@code plan} has been asking a stand-in until now.
 *
 * <p>It delegates and nothing more: the check itself, and its cache, live in {@code coaching},
 * which is the only module that knows when the answer changes (docs/02 §2.4).
 */
@Component("planCoachingAdapter")
@RequiredArgsConstructor
public class CoachingAdapter implements CoachingPort {

    private final CoachingFacade coaching;

    @Override
    public boolean hasActiveTrainer(UUID userId) {
        return coaching.hasActiveTrainer(userId);
    }

    @Override
    public boolean isActiveTrainerOf(UUID trainerId, UUID clientId) {
        return coaching.hasActiveRelation(trainerId, clientId);
    }
}
