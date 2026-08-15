package com.fitness.exercise.spi;

import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile({"local", "test"})
@RequiredArgsConstructor
public class LocalExerciseMediaAdapter implements ExerciseMediaPort {

    @Override
    public UUID importImage(String stableExternalId, byte[] content, String contentType) {
        Objects.requireNonNull(content, "content");
        Objects.requireNonNull(contentType, "contentType");
        String key = "exercise:" + Objects.requireNonNull(stableExternalId, "stableExternalId");
        return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public boolean isUsable(UUID mediaId, UUID ownerUserId) {
        Objects.requireNonNull(mediaId, "mediaId");
        Objects.requireNonNull(ownerUserId, "ownerUserId");
        return true;
    }
}
