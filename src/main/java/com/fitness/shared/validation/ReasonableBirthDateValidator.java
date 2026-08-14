package com.fitness.shared.validation;

import java.time.Clock;
import java.time.LocalDate;
import java.time.Period;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import org.jspecify.annotations.Nullable;

final class ReasonableBirthDateValidator implements ConstraintValidator<ReasonableBirthDate, LocalDate> {

    private final Clock clock;
    private int minAge;
    private int maxAge;

    ReasonableBirthDateValidator(Clock clock) {
        this.clock = clock;
    }

    @Override
    public void initialize(ReasonableBirthDate annotation) {
        if (annotation.minAge() < 0 || annotation.maxAge() < annotation.minAge()) {
            throw new IllegalArgumentException("Invalid reasonable birth-date age range");
        }
        minAge = annotation.minAge();
        maxAge = annotation.maxAge();
    }

    @Override
    public boolean isValid(@Nullable LocalDate value, ConstraintValidatorContext context) {
        if (value == null) {
            return true;
        }
        LocalDate today = LocalDate.now(clock);
        if (value.isAfter(today)) {
            return false;
        }
        int age = Period.between(value, today).getYears();
        return age >= minAge && age <= maxAge;
    }
}
