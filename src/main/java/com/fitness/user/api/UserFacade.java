package com.fitness.user.api;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Stable, deliberately small user read API for the other application modules. */
public interface UserFacade {

    UserSummary requireUser(UUID userId);

    Map<UUID, UserSummary> findUsers(Set<UUID> userIds);

    TrainerPublicProfile requirePublicTrainer(UUID trainerUserId);

    /**
     * The language this person reads, as a BCP 47 tag.
     *
     * <p>Here because docs/20 §20.2 puts settings in this module and docs/12 §12.4 takes the
     * language of an email from the recipient's settings — so {@code notification} has to be able
     * to ask, and this is the only thing it asks about somebody's preferences.
     *
     * <p>Empty when the profile does not exist yet. A verification email is sent seconds after
     * registration, and the profile that {@code AccountRegistered} creates may not have been
     * written by then; the caller falls back to the default language rather than failing.
     */
    Optional<String> preferredLanguage(UUID userId);

    /**
     * Identifiers of people whose name contains this fragment, at most {@code limit} of them.
     *
     * <p>Added for the account search of docs/13 §13.1. Identifiers only: {@code admin} needs to
     * turn "Иванов" into a filter over accounts, and this is the narrowest thing that does it
     * without either module reading the other's tables.
     */
    List<UUID> findIdsByNameContaining(String fragment, int limit);
}
