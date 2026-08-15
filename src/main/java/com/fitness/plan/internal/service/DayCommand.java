package com.fitness.plan.internal.service;

import org.jspecify.annotations.Nullable;

/** The editable fields of a training day. */
public record DayCommand(String name, @Nullable String note) {
}
