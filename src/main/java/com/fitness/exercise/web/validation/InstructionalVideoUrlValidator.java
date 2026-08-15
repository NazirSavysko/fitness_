package com.fitness.exercise.web.validation;

import com.fitness.exercise.internal.video.VideoUrlResolver;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;

@RequiredArgsConstructor
public final class InstructionalVideoUrlValidator implements ConstraintValidator<InstructionalVideoUrl, String> {

    private final VideoUrlResolver resolver;

    @Override
    public boolean isValid(@Nullable String value, ConstraintValidatorContext context) {
        if (value == null) {
            return true;
        }
        try {
            resolver.resolve(value);
            return true;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }
}
