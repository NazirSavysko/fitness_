package com.fitness.shared.validation;

import java.time.Clock;
import java.time.LocalDate;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import org.jspecify.annotations.Nullable;

final class NotFutureLocalDateValidator implements ConstraintValidator<NotFutureDate, LocalDate> {

    private final Clock clock;

    NotFutureLocalDateValidator(Clock clock) {
        this.clock = clock;
    }

    @Override
    public boolean isValid(@Nullable LocalDate value, ConstraintValidatorContext context) {
        return value == null || !value.isAfter(LocalDate.now(clock));
    }
}
