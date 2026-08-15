package com.fitness.plan.spi.temporary;

import com.fitness.plan.spi.CoachingPort;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Until {@code coaching} exists nobody has a trainer, so everybody manages their own programmes
 * and no trainer can reach anybody else's.
 */
@Component
@TemporaryPortImplementation(replacedBy = "coaching")
public class TemporaryCoachingAdapter implements CoachingPort {

    @Override
    public boolean hasActiveTrainer(UUID userId) {
        return false;
    }

    @Override
    public boolean isActiveTrainerOf(UUID trainerId, UUID clientId) {
        return false;
    }
}
