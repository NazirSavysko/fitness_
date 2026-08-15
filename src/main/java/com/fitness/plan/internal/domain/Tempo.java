package com.fitness.plan.internal.domain;

import java.util.Objects;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * docs/05 §5.6: lowering, pause at the bottom, lifting, pause at the top — {@code "3-1-1-0"}.
 */
public record Tempo(String value) {

    private static final Pattern FORMAT = Pattern.compile("^[0-9]-[0-9]-[0-9]-[0-9]$");

    public Tempo {
        Objects.requireNonNull(value, "value");
        if (!FORMAT.matcher(value).matches()) {
            throw new IllegalArgumentException("A tempo must look like 3-1-1-0");
        }
    }

    public static @Nullable Tempo parse(@Nullable String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return new Tempo(value.trim());
    }

    public static boolean isValid(String value) {
        return FORMAT.matcher(value).matches();
    }
}
