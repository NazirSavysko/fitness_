package com.fitness.user.api.event;

import java.time.Instant;
import java.util.UUID;

public record UserProfileCreated(UUID eventId, UUID userId, Instant occurredAt) {
}
