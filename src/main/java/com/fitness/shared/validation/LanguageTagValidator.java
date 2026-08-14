package com.fitness.shared.validation;

import java.util.IllformedLocaleException;
import java.util.Locale;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import org.jspecify.annotations.Nullable;

final class LanguageTagValidator implements ConstraintValidator<ValidLanguageTag, String> {

    @Override
    public boolean isValid(@Nullable String value, ConstraintValidatorContext context) {
        if (value == null) {
            return true;
        }
        if (value.isBlank() || !value.equals(value.strip())) {
            return false;
        }
        try {
            return !new Locale.Builder().setLanguageTag(value).build().getLanguage().isBlank();
        } catch (IllformedLocaleException exception) {
            return false;
        }
    }
}
