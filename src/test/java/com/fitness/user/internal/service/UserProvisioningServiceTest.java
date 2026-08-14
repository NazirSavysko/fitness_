package com.fitness.user.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.user.api.event.UserProfileCreated;
import com.fitness.user.internal.repository.UserProfileRepository;
import com.fitness.user.internal.repository.UserSettingsRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

class UserProvisioningServiceTest {

    private static final Instant NOW = Instant.parse("2026-08-14T12:00:00Z");

    @Test
    void concurrentSafeUpsertPublishesCreatedEventOnlyForTheWinningInsert() {
        CurrentUserProvider currentUserProvider = org.mockito.Mockito.mock(CurrentUserProvider.class);
        UserProfileRepository profileRepository = org.mockito.Mockito.mock(UserProfileRepository.class);
        UserSettingsRepository settingsRepository = org.mockito.Mockito.mock(UserSettingsRepository.class);
        ApplicationEventPublisher eventPublisher = org.mockito.Mockito.mock(ApplicationEventPublisher.class);
        UUID userId = UUID.randomUUID();
        when(profileRepository.insertProvisioned(userId, NOW)).thenReturn(1, 0);
        when(profileRepository.existsById(userId)).thenReturn(true);

        UserProvisioningService service = new UserProvisioningService(
                currentUserProvider,
                profileRepository,
                settingsRepository,
                eventPublisher,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );

        ProvisionedUser first = service.ensureProvisioned(userId);
        ProvisionedUser repeated = service.ensureProvisioned(userId);

        assertThat(first).isEqualTo(new ProvisionedUser(userId, true));
        assertThat(repeated).isEqualTo(new ProvisionedUser(userId, false));
        verify(settingsRepository, times(2)).insertDefaults(userId, NOW);
        ArgumentCaptor<UserProfileCreated> event = ArgumentCaptor.forClass(UserProfileCreated.class);
        verify(eventPublisher).publishEvent(event.capture());
        assertThat(event.getValue().eventId()).isNotNull();
        assertThat(event.getValue().userId()).isEqualTo(userId);
        assertThat(event.getValue().occurredAt()).isEqualTo(NOW);
    }
}
