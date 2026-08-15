package com.fitness.exercise.api.event;

import java.time.Instant;
import java.util.UUID;

public record ExerciseDeleted(UUID eventId, UUID exerciseId, Instant occurredAt) {
}
