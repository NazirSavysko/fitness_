package com.fitness.exercise.web.validation;

import com.fitness.exercise.internal.service.ExerciseReferenceService;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;

@RequiredArgsConstructor
public final class KnownMuscleGroupValidator implements ConstraintValidator<KnownMuscleGroup, UUID> {

    private final ExerciseReferenceService references;

    @Override
    public boolean isValid(@Nullable UUID id, ConstraintValidatorContext context) {
        return id == null || references.isKnownMuscleGroup(id);
    }
}
