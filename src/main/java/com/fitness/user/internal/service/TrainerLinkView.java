package com.fitness.user.internal.service;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record TrainerLinkView(UUID id, String url, @Nullable String title, int sortOrder) {
}
