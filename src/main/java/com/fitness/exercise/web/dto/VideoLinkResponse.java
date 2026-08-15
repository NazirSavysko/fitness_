package com.fitness.exercise.web.dto;

import com.fitness.exercise.internal.video.VideoProvider;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record VideoLinkResponse(
        UUID id,
        VideoProvider provider,
        String videoKey,
        String originalUrl,
        @Nullable Integer startSeconds,
        @Nullable String title
) {
}
