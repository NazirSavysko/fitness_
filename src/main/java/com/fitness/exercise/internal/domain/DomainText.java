package com.fitness.exercise.internal.domain;

import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

final class DomainText {

    private static final Pattern HTML_TAG = Pattern.compile("<\\s*/?\\s*[a-zA-Z][^>]*>");
    private static final Pattern SCRIPT = Pattern.compile("(?i)javascript\\s*:|<\\s*script");

    private DomainText() {
    }

    static @Nullable String optional(@Nullable String value, int maximumLength, String field) {
        if (value == null) {
            return null;
        }
        String candidate = value.trim();
        if (candidate.isEmpty()) {
            return null;
        }
        if (candidate.length() > maximumLength) {
            throw new IllegalArgumentException(field + " exceeds " + maximumLength + " characters");
        }
        if (HTML_TAG.matcher(candidate).find() || SCRIPT.matcher(candidate).find()) {
            throw new IllegalArgumentException(field + " contains unsafe markup");
        }
        return candidate;
    }
}
