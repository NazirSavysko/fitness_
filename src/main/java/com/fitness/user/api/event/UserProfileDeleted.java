package com.fitness.user.api.event;

import java.time.Instant;
import java.util.UUID;

public record UserProfileDeleted(UUID eventId, UUID userId, Instant occurredAt) {
}
