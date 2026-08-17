package com.fitness.user.internal.service;

import com.fitness.auth.api.event.AccountDeleted;
import com.fitness.user.api.event.UserProfileDeleted;
import com.fitness.user.internal.repository.UserProfileRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Every module that erases data on {@code AccountDeleted} names one of these, so the bean name is
 * given explicitly: four classes with the same simple name would otherwise collide during scanning.
 */
@Component("userAccountDeletedListener")
public class AccountDeletedListener {

    private final UserProfileRepository profileRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public AccountDeletedListener(
            UserProfileRepository profileRepository,
            ApplicationEventPublisher eventPublisher,
            Clock clock
    ) {
        this.profileRepository = profileRepository;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    @ApplicationModuleListener
    public void on(AccountDeleted event) {
        if (profileRepository.deleteOwnedProfile(event.userId()) == 1) {
            Instant occurredAt = clock.instant();
            eventPublisher.publishEvent(new UserProfileDeleted(
                    UUID.randomUUID(), event.userId(), occurredAt));
        }
    }
}
