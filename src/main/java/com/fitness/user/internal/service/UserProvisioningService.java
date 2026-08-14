package com.fitness.user.internal.service;

import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.NotFoundException;
import com.fitness.user.api.event.UserProfileCreated;
import com.fitness.user.internal.repository.UserProfileRepository;
import com.fitness.user.internal.repository.UserSettingsRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserProvisioningService {

    private final CurrentUserProvider currentUserProvider;
    private final UserProfileRepository profileRepository;
    private final UserSettingsRepository settingsRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public UserProvisioningService(
            CurrentUserProvider currentUserProvider,
            UserProfileRepository profileRepository,
            UserSettingsRepository settingsRepository,
            ApplicationEventPublisher eventPublisher,
            Clock clock
    ) {
        this.currentUserProvider = currentUserProvider;
        this.profileRepository = profileRepository;
        this.settingsRepository = settingsRepository;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    @Transactional
    public ProvisionedUser ensureCurrentUserProvisioned() {
        return ensureProvisioned(currentUserProvider.requireCurrentUser().userId());
    }

    @Transactional
    public ProvisionedUser ensureProvisioned(UUID userId) {
        Instant now = clock.instant();
        boolean newlyCreated = profileRepository.insertProvisioned(userId, now) == 1;
        settingsRepository.insertDefaults(userId, now);

        if (!profileRepository.existsById(userId)) {
            throw new NotFoundException(
                    ErrorCode.USER_PROFILE_NOT_FOUND,
                    "The user profile could not be provisioned"
            );
        }
        if (newlyCreated) {
            eventPublisher.publishEvent(new UserProfileCreated(UUID.randomUUID(), userId, now));
        }
        return new ProvisionedUser(userId, newlyCreated);
    }
}
