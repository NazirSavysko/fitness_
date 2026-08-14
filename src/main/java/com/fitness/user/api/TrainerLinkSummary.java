package com.fitness.user.api;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record TrainerLinkSummary(UUID id, String url, @Nullable String title, int sortOrder) {
}
