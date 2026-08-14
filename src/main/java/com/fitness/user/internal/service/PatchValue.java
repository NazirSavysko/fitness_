package com.fitness.user.internal.service;

import java.util.Objects;
import org.jspecify.annotations.Nullable;

/** Represents the three JSON Merge Patch states: absent, explicit null, and value. */
public record PatchValue<T>(boolean present, @Nullable T value) {

    public PatchValue {
        if (!present && value != null) {
            throw new IllegalArgumentException("An absent patch value cannot carry a value");
        }
    }

    public static <T> PatchValue<T> absent() {
        return new PatchValue<>(false, null);
    }

    public static <T> PatchValue<T> of(T value) {
        return new PatchValue<>(true, Objects.requireNonNull(value, "value"));
    }

    public static <T> PatchValue<T> clear() {
        return new PatchValue<>(true, null);
    }
}
