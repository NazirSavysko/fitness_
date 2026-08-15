package com.fitness.exercise.web.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import org.jspecify.annotations.Nullable;

public final class StartOffsetWithinVideoValidator
        implements ConstraintValidator<StartOffsetWithinVideo, VideoLinkInput> {

    @Override
    public boolean isValid(@Nullable VideoLinkInput value, ConstraintValidatorContext context) {
        if (value == null || value.startSeconds() == null) {
            return true;
        }
        String property = value.url() == null || value.url().isBlank() ? "url" : "startSeconds";
        boolean valid = property.equals("startSeconds") && value.startSeconds() >= 0;
        if (valid) {
            return true;
        }
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
                .addPropertyNode(property)
                .addConstraintViolation();
        return false;
    }
}
