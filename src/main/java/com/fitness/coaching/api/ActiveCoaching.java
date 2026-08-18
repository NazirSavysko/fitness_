package com.fitness.coaching.api;

import java.util.Objects;
import java.util.UUID;

/** One live trainer-client pair. */
public record ActiveCoaching(UUID trainerUserId, UUID clientUserId) {

    public ActiveCoaching {
        Objects.requireNonNull(trainerUserId, "trainerUserId");
        Objects.requireNonNull(clientUserId, "clientUserId");
    }
}
