package com.fitness.shared.validation;

import java.time.Clock;
import java.time.Instant;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import org.jspecify.annotations.Nullable;

final class NotFutureInstantValidator implements ConstraintValidator<NotFutureDate, Instant> {

    private final Clock clock;

    NotFutureInstantValidator(Clock clock) {
        this.clock = clock;
    }

    @Override
    public boolean isValid(@Nullable Instant value, ConstraintValidatorContext context) {
        return value == null || !value.isAfter(clock.instant());
    }
}
