package com.fitness.exercise.web.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import org.jspecify.annotations.Nullable;

public final class ValidExerciseNameValidator implements ConstraintValidator<ValidExerciseName, String> {

    @Override
    public boolean isValid(@Nullable String value, ConstraintValidatorContext context) {
        if (value == null) {
            return true;
        }
        String normalized = normalize(value);
        return normalized.length() >= 2
                && normalized.length() <= 120
                && value.codePoints().noneMatch(Character::isISOControl);
    }

    public static String normalize(String value) {
        StringBuilder normalized = new StringBuilder(value.length());
        boolean afterWhitespace = false;
        for (int codePoint : value.strip().codePoints().toArray()) {
            if (Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint)) {
                afterWhitespace = normalized.length() > 0;
            } else {
                if (afterWhitespace) {
                    normalized.append(' ');
                    afterWhitespace = false;
                }
                normalized.appendCodePoint(codePoint);
            }
        }
        return normalized.toString();
    }
}
