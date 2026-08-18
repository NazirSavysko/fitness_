package com.fitness.plan.web.validation;

import com.fitness.exercise.api.ExerciseFacade;
import com.fitness.exercise.api.ExerciseSummary;
import com.fitness.plan.internal.domain.MeasurementTargets;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;

/**
 * The measurement type comes from the catalogue facade, never from the catalogue tables. When the
 * request does not name an exercise — a patch that leaves the movement alone — the check belongs to
 * the service, which knows which exercise is planned.
 *
 * <p>This asks only whether a target that <em>was</em> sent contradicts the measurement type. It
 * does not ask whether a target is missing: docs/05 §5.8 has the server substitute what the builder
 * left out, so an absent {@code targetRepsMin} is the ordinary case rather than a bad request.
 */
@RequiredArgsConstructor
public final class MeasurementCompatibleTargetsValidator
        implements ConstraintValidator<MeasurementCompatibleTargets, MeasurementTargetsInput> {

    private static final String MESSAGE = "{fitness.validation.plan.measurement-targets.incompatible}";

    private final ExerciseFacade exercises;

    @Override
    public boolean isValid(@Nullable MeasurementTargetsInput value, ConstraintValidatorContext context) {
        if (value == null || value.exerciseId() == null) {
            return true;
        }
        UUID exerciseId = value.exerciseId();
        Optional<ExerciseSummary> summary = exercises.findById(exerciseId);
        if (summary.isEmpty()) {
            // An unknown exercise is reported by the service with its own error code.
            return true;
        }
        List<String> violations = MeasurementTargets.incompatibilities(
                summary.get().measurementType(),
                value.targetRepsMin() != null || value.targetRepsMax() != null,
                value.targetWeightKg() != null,
                value.targetPercentOfOneRepMax() != null,
                value.targetDurationSec() != null,
                value.targetDistanceM() != null);
        if (violations.isEmpty()) {
            return true;
        }
        context.disableDefaultConstraintViolation();
        for (String property : violations) {
            context.buildConstraintViolationWithTemplate(MESSAGE)
                    .addPropertyNode(property)
                    .addConstraintViolation();
        }
        return false;
    }
}
