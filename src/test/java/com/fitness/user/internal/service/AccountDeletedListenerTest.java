package com.fitness.user.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fitness.auth.api.event.AccountDeleted;
import com.fitness.user.api.event.UserProfileDeleted;
import com.fitness.user.internal.repository.UserProfileRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

class AccountDeletedListenerTest {

    private static final Instant NOW = Instant.parse("2026-08-14T12:00:00Z");

    @Test
    void deletesOnlyOwnedAggregateAndPublishesProfileDeletedOnceAcrossRetries() {
        UserProfileRepository profileRepository = org.mockito.Mockito.mock(UserProfileRepository.class);
        ApplicationEventPublisher eventPublisher = org.mockito.Mockito.mock(ApplicationEventPublisher.class);
        UUID userId = UUID.randomUUID();
        when(profileRepository.deleteOwnedProfile(userId)).thenReturn(1, 0);
        AccountDeletedListener listener = new AccountDeletedListener(
                profileRepository,
                eventPublisher,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
        AccountDeleted event = new AccountDeleted(UUID.randomUUID(), userId, NOW.minusSeconds(1));

        listener.on(event);
        listener.on(event);

        verify(profileRepository, times(2)).deleteOwnedProfile(userId);
        ArgumentCaptor<UserProfileDeleted> deleted = ArgumentCaptor.forClass(UserProfileDeleted.class);
        verify(eventPublisher).publishEvent(deleted.capture());
        assertThat(deleted.getValue().eventId()).isNotNull();
        assertThat(deleted.getValue().userId()).isEqualTo(userId);
        assertThat(deleted.getValue().occurredAt()).isEqualTo(NOW);
    }
}
