package com.fitness.exercise.internal.service;

import org.jspecify.annotations.Nullable;

public record VideoCommand(String originalUrl, @Nullable Integer startSeconds, @Nullable String title) {
}
