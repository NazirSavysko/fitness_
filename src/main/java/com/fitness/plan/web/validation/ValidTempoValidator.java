package com.fitness.plan.web.validation;

import com.fitness.plan.internal.domain.Tempo;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import org.jspecify.annotations.Nullable;

public final class ValidTempoValidator implements ConstraintValidator<ValidTempo, String> {

    @Override
    public boolean isValid(@Nullable String value, ConstraintValidatorContext context) {
        return value == null || value.isBlank() || Tempo.isValid(value.trim());
    }
}
