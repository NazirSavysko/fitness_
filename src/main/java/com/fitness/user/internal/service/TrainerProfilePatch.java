package com.fitness.user.internal.service;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

public record TrainerProfilePatch(
        PatchValue<String> about,
        PatchValue<Integer> experienceYears,
        PatchValue<String> education,
        PatchValue<Boolean> acceptingClients,
        PatchValue<List<UUID>> specializationIds,
        PatchValue<List<TrainerLinkCommand>> links
) {
    public TrainerProfilePatch {
        Objects.requireNonNull(about, "about");
        Objects.requireNonNull(experienceYears, "experienceYears");
        Objects.requireNonNull(education, "education");
        Objects.requireNonNull(acceptingClients, "acceptingClients");
        Objects.requireNonNull(specializationIds, "specializationIds");
        Objects.requireNonNull(links, "links");
    }

    public static TrainerProfilePatch empty() {
        return new TrainerProfilePatch(
                PatchValue.absent(), PatchValue.absent(), PatchValue.absent(),
                PatchValue.absent(), PatchValue.absent(), PatchValue.absent()
        );
    }
}
