package com.fitness.user.internal.service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record TrainerProfileView(
        UUID userId,
        @Nullable String about,
        @Nullable Integer experienceYears,
        @Nullable String education,
        boolean acceptingClients,
        List<SpecializationView> specializations,
        List<TrainerLinkView> links,
        Instant createdAt,
        Instant updatedAt,
        long version
) {
    public TrainerProfileView {
        specializations = List.copyOf(specializations);
        links = List.copyOf(links);
    }
}
