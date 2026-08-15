package com.fitness.exercise.web.validation;

import com.fitness.exercise.internal.service.ExerciseReferenceService;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.Collection;
import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;

@RequiredArgsConstructor
public final class KnownEquipmentValidator implements ConstraintValidator<KnownEquipment, Collection<UUID>> {

    private final ExerciseReferenceService references;

    @Override
    public boolean isValid(@Nullable Collection<UUID> ids, ConstraintValidatorContext context) {
        if (ids == null) {
            return true;
        }
        if (ids.stream().anyMatch(Objects::isNull)) {
            return false;
        }
        return references.unknownEquipmentIds(ids).isEmpty();
    }
}
