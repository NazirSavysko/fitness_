package com.fitness.shared.web;

import org.jspecify.annotations.Nullable;

public record ValidationViolation(
        String field,
        @Nullable String rejectedValue,
        String code,
        String message) {
}
