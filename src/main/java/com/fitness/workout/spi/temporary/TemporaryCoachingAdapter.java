package com.fitness.workout.spi.temporary;

import com.fitness.workout.spi.CoachingPort;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Until {@code coaching} exists nobody has a trainer. Sessions are therefore private to the person
 * who recorded them, and video upload is refused for the reason docs/11 §11.2 gives: there is
 * nobody to show the footage to.
 */
@Component
@TemporaryPortImplementation(replacedBy = "coaching")
public class TemporaryCoachingAdapter implements CoachingPort {

    @Override
    public boolean isActiveTrainerOf(UUID trainerId, UUID clientId) {
        return false;
    }

    @Override
    public boolean hasActiveTrainer(UUID userId) {
        return false;
    }
}
