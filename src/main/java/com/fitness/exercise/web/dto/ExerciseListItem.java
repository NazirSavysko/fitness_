package com.fitness.exercise.web.dto;

import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record ExerciseListItem(
        UUID id,
        String name,
        MuscleGroupResponse primaryMuscleGroup,
        List<EquipmentResponse> equipment,
        @Nullable UUID imageMediaId,
        boolean favorite,
        boolean personal
) {

    public ExerciseListItem {
        equipment = List.copyOf(equipment);
    }
}
