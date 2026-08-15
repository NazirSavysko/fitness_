package com.fitness.exercise.web.validation;

import com.fitness.exercise.api.MeasurementType;
import com.fitness.exercise.internal.domain.ExerciseCharacter;
import com.fitness.exercise.internal.domain.Laterality;
import com.fitness.exercise.internal.domain.MovementType;
import com.fitness.exercise.internal.service.ExerciseReferenceService;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.Collection;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;

@RequiredArgsConstructor
public final class ConsistentMeasurementValidator
        implements ConstraintValidator<ConsistentMeasurement, ConsistentMeasurementInput> {

    private static final String WEIGHTED_REPS_ONLY =
            "{fitness.validation.measurement.weighted-reps-only}";
    private static final String DISTANCE_ISOLATION =
            "{fitness.validation.measurement.distance-isolation}";
    private static final String UNILATERAL_CARDIO =
            "{fitness.validation.measurement.unilateral-cardio}";

    private final ExerciseReferenceService references;

    @Override
    public boolean isValid(@Nullable ConsistentMeasurementInput value, ConstraintValidatorContext context) {
        if (value == null) {
            return true;
        }
        boolean valid = true;
        context.disableDefaultConstraintViolation();

        MeasurementType measurementType = value.measurementType();
        if (measurementType != null) {
            switch (measurementType) {
                case REPS_ONLY -> {
                    if (containsWeightedEquipment(value.equipmentIds())) {
                        violation(context, WEIGHTED_REPS_ONLY, "measurementType");
                        valid = false;
                    }
                }
                case DISTANCE_TIME -> {
                    if (value.character() == ExerciseCharacter.ISOLATION) {
                        violation(context, DISTANCE_ISOLATION, "character");
                        valid = false;
                    }
                }
                case WEIGHT_REPS, TIME -> {
                    // No measurement-specific cross-field restriction.
                }
            }
        }
        if (value.laterality() == Laterality.UNILATERAL && value.movementType() == MovementType.CARDIO) {
            violation(context, UNILATERAL_CARDIO, "laterality");
            valid = false;
        }
        return valid;
    }

    private boolean containsWeightedEquipment(@Nullable Collection<UUID> equipmentIds) {
        if (equipmentIds == null || equipmentIds.isEmpty()) {
            return false;
        }
        Set<String> codes = references.activeEquipmentCodes(
                equipmentIds.stream().filter(Objects::nonNull).toList()
        );
        return codes.contains("BARBELL") || codes.contains("DUMBBELL");
    }

    private static void violation(ConstraintValidatorContext context, String message, String property) {
        context.buildConstraintViolationWithTemplate(message)
                .addPropertyNode(property)
                .addConstraintViolation();
    }
}
