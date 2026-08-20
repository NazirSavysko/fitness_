package com.fitness.notification.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fitness.notification.internal.domain.NotificationPreferences;
import com.fitness.notification.internal.domain.NotificationSetting;
import com.fitness.notification.internal.domain.NotificationType;
import com.fitness.notification.internal.repository.NotificationPreferencesRepository;
import com.fitness.notification.internal.repository.NotificationSettingRepository;
import com.fitness.shared.error.ApiException;
import com.fitness.shared.error.ErrorCode;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** docs/12 §12.2 and docs/52 §9. */
class NotificationSettingsServiceTest {

    private static final Instant NOW = Instant.parse("2026-08-20T09:00:00Z");
    private static final UUID USER = UUID.randomUUID();

    private final NotificationSettingRepository settings = mock(NotificationSettingRepository.class);
    private final NotificationPreferencesRepository preferences =
            mock(NotificationPreferencesRepository.class);
    private final NotificationSettingsService service = new NotificationSettingsService(
            settings, preferences, Clock.fixed(NOW, ZoneOffset.UTC));

    /** docs/52 §9: a person with no settings row gets the defaults, and the defaults are on. */
    @Test
    void withNoRowsEverythingOptionalIsOn() {
        when(settings.findByUserId(USER)).thenReturn(List.of());
        when(preferences.findById(USER)).thenReturn(Optional.empty());

        NotificationSettingsView view = service.read(USER);

        assertThat(view.optionalEnabled()).isTrue();
        assertThat(view.digestMode()).isFalse();
        assertThat(view.types()).containsEntry(NotificationType.MESSAGE_RECEIVED, true);
        assertThat(view.types()).doesNotContainKey(NotificationType.PASSWORD_RESET);
    }

    @Test
    void anAbsentRowStillMeansYes() {
        when(preferences.findById(USER)).thenReturn(Optional.empty());
        when(settings.findByUserIdAndType(USER, NotificationType.VIDEO_EXPIRING))
                .thenReturn(Optional.empty());

        assertThat(service.wants(USER, NotificationType.VIDEO_EXPIRING)).isTrue();
    }

    @Test
    void switchingOffATypeStopsIt() {
        when(preferences.findById(USER)).thenReturn(Optional.empty());
        when(settings.findByUserIdAndType(USER, NotificationType.MESSAGE_RECEIVED))
                .thenReturn(Optional.of(
                        new NotificationSetting(USER, NotificationType.MESSAGE_RECEIVED, false, NOW)));

        assertThat(service.wants(USER, NotificationType.MESSAGE_RECEIVED)).isFalse();
    }

    @Test
    @DisplayName("The master switch silences everything optional and nothing else")
    void theMasterSwitchDoesNotReachSecurityTypes() {
        NotificationPreferences stored = new NotificationPreferences(USER, NOW);
        stored.update(false, false, NOW);
        when(preferences.findById(USER)).thenReturn(Optional.of(stored));

        assertThat(service.wants(USER, NotificationType.MESSAGE_RECEIVED)).isFalse();
        assertThat(service.wants(USER, NotificationType.PASSWORD_RESET)).isTrue();
        assertThat(service.wants(USER, NotificationType.ACCOUNT_BLOCKED)).isTrue();
    }

    /**
     * docs/52 §9: rejected, not silently ignored. A screen that reports success and changes nothing
     * is how somebody comes to believe they turned off a notification they will still receive.
     */
    @Test
    void switchingOffASecurityTypeIsRefused() {
        assertThatThrownBy(() -> service.update(USER, new NotificationSettingsPatch(
                null, null, Map.of(NotificationType.PASSWORD_RESET, false))))
                .isInstanceOfSatisfying(ApiException.class, failure ->
                        assertThat(failure.code()).isEqualTo(ErrorCode.NOTIFICATION_TYPE_NOT_OPTIONAL));

        verify(settings, never()).save(any());
        verify(preferences, never()).save(any());
    }

    /** Leaving a security type on is not a change, so it is not an error either. */
    @Test
    void confirmingASecurityTypeIsOnIsAccepted() {
        when(settings.findByUserId(USER)).thenReturn(List.of());
        when(preferences.findById(USER)).thenReturn(Optional.empty());
        when(settings.findByUserIdAndType(any(), any())).thenReturn(Optional.empty());

        assertThat(service.update(USER, new NotificationSettingsPatch(
                null, null, Map.of(NotificationType.ACCOUNT_BLOCKED, true))))
                .isNotNull();
    }
}
