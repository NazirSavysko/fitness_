package com.fitness.auth.web.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.Locale;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/** Stricter than {@code @Email}: bounded length, one at-sign, a real domain label, no whitespace. */
public final class ValidEmailValidator implements ConstraintValidator<ValidEmail, String> {

    private static final Pattern ADDRESS = Pattern.compile(
            "^[A-Za-z0-9!#$%&'*+/=?^_`{|}~.-]{1,64}@"
                    + "[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?"
                    + "(?:\\.[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)+$");

    @Override
    public boolean isValid(@Nullable String value, ConstraintValidatorContext context) {
        if (value == null) {
            return true;
        }
        String candidate = value.strip().toLowerCase(Locale.ROOT);
        return candidate.length() >= 3
                && candidate.length() <= 254
                && !candidate.startsWith(".")
                && !candidate.contains("..")
                && ADDRESS.matcher(candidate).matches();
    }
}
