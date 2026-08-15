package com.fitness.shared.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

public final class SafeRichTextValidator implements ConstraintValidator<SafeRichText, String> {

    private static final Pattern HTML_TAG = Pattern.compile("(?is)<\\s*/?\\s*[a-z][^>]*>");
    private static final Pattern SCRIPT_CONTENT = Pattern.compile(
            "(?is)(?:javascript\\s*:|vbscript\\s*:|data\\s*:\\s*text/html|on[a-z]+\\s*=|<\\s*script\\b)"
    );

    private int max;

    @Override
    public void initialize(SafeRichText annotation) {
        if (annotation.max() < 0) {
            throw new IllegalArgumentException("SafeRichText max must not be negative");
        }
        max = annotation.max();
    }

    @Override
    public boolean isValid(@Nullable String value, ConstraintValidatorContext context) {
        return value == null
                || value.length() <= max
                && !HTML_TAG.matcher(value).find()
                && !SCRIPT_CONTENT.matcher(value).find();
    }
}
