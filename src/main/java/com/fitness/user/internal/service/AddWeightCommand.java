package com.fitness.user.internal.service;

import java.math.BigDecimal;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

public record AddWeightCommand(BigDecimal weightKg, @Nullable Instant measuredAt) {
}
