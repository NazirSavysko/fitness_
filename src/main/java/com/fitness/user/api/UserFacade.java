package com.fitness.user.api;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Stable, deliberately small user read API for the other application modules. */
public interface UserFacade {

    UserSummary requireUser(UUID userId);

    Map<UUID, UserSummary> findUsers(Set<UUID> userIds);

    TrainerPublicProfile requirePublicTrainer(UUID trainerUserId);
}
