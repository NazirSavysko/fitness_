package com.fitness.exercise.spi;

import java.util.UUID;

public interface ExerciseMediaPort {

    /**
     * Imports an image idempotently. Reusing the same stable external id must return the same
     * logical media id and must not create a duplicate blob.
     */
    UUID importImage(String stableExternalId, byte[] content, String contentType);

    boolean isUsable(UUID mediaId, UUID ownerUserId);
}
