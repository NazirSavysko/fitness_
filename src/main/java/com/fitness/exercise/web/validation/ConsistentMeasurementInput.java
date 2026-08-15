package com.fitness.exercise.web.validation;

import com.fitness.exercise.api.MeasurementType;
import com.fitness.exercise.internal.domain.ExerciseCharacter;
import com.fitness.exercise.internal.domain.Laterality;
import com.fitness.exercise.internal.domain.MovementType;
import java.util.Collection;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public interface ConsistentMeasurementInput {

    @Nullable MeasurementType measurementType();

    @Nullable ExerciseCharacter character();

    @Nullable MovementType movementType();

    @Nullable Laterality laterality();

    @Nullable Collection<UUID> equipmentIds();
}
