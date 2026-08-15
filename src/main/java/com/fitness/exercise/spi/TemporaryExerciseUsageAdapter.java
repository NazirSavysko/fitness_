package com.fitness.exercise.spi;

import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class TemporaryExerciseUsageAdapter implements ExerciseUsagePort {

    @Override
    public boolean isUsed(UUID exerciseId) {
        return false;
    }
}
