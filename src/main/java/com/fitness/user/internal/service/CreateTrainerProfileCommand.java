package com.fitness.user.internal.service;

import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record CreateTrainerProfileCommand(
        @Nullable String about,
        @Nullable Integer experienceYears,
        @Nullable String education,
        boolean acceptingClients,
        List<UUID> specializationIds,
        List<TrainerLinkCommand> links
) {
    public CreateTrainerProfileCommand {
        specializationIds = List.copyOf(specializationIds);
        links = List.copyOf(links);
    }
}
