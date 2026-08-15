package com.fitness.exercise.spi;

import java.util.UUID;

public interface ExerciseUsagePort {

    boolean isUsed(UUID exerciseId);
}
