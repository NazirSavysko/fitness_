package com.fitness.user.api;

import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record TrainerPublicProfile(
        UUID userId,
        @Nullable String displayName,
        @Nullable UUID photoMediaId,
        @Nullable String about,
        @Nullable Integer experienceYears,
        @Nullable String education,
        boolean acceptingClients,
        List<TrainerSpecializationSummary> specializations,
        List<TrainerLinkSummary> links
) {
    public TrainerPublicProfile {
        specializations = List.copyOf(specializations);
        links = List.copyOf(links);
    }
}
