package com.fitness.exercise.internal.service;

import com.fitness.exercise.internal.video.VideoProvider;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record VideoView(
        UUID id,
        String originalUrl,
        VideoProvider provider,
        String videoKey,
        @Nullable Integer startSeconds,
        @Nullable String title
) {
}
