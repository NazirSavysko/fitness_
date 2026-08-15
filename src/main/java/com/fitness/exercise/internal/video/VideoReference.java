package com.fitness.exercise.internal.video;

import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record VideoReference(VideoProvider provider, String key, @Nullable Integer startSeconds) {

    public VideoReference {
        Objects.requireNonNull(provider, "provider");
        Objects.requireNonNull(key, "key");
        if (key.isBlank()) {
            throw new IllegalArgumentException("Video key must not be blank");
        }
        if (startSeconds != null && startSeconds < 0) {
            throw new IllegalArgumentException("Video start offset must not be negative");
        }
    }

    public VideoReference withStartSeconds(@Nullable Integer explicitStartSeconds) {
        return explicitStartSeconds == null
                ? this
                : new VideoReference(provider, key, explicitStartSeconds);
    }
}
