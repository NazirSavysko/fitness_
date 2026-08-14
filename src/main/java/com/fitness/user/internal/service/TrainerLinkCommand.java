package com.fitness.user.internal.service;

import org.jspecify.annotations.Nullable;

public record TrainerLinkCommand(String url, @Nullable String title) {
}
