package com.fitness.user.internal.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record WeightEntryView(
        UUID id,
        BigDecimal weightKg,
        Instant measuredAt,
        Instant createdAt
) {
}
