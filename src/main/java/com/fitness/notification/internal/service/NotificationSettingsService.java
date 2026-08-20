package com.fitness.notification.internal.service;

import com.fitness.notification.internal.domain.NotificationPreferences;
import com.fitness.notification.internal.domain.NotificationRules;
import com.fitness.notification.internal.domain.NotificationSetting;
import com.fitness.notification.internal.domain.NotificationType;
import com.fitness.notification.internal.repository.NotificationPreferencesRepository;
import com.fitness.notification.internal.repository.NotificationSettingRepository;
import com.fitness.shared.error.BadRequestException;
import com.fitness.shared.error.ErrorCode;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * What each person has chosen to receive (docs/12 §12.2).
 *
 * <p>Two invariants, and both of them are refusals rather than corrections:
 *
 * <ul>
 *   <li><strong>Absence is not a decision.</strong> Somebody who has never opened the settings
 *       screen receives everything; there is no row to create first and no migration that has to
 *       back-fill one.
 *   <li><strong>A security type cannot be switched off.</strong> Asking to is rejected with an
 *       error, not accepted and quietly ignored — docs/52 §9. A screen that reports success and
 *       changes nothing is how somebody comes to believe they turned off a notification they will
 *       still get.
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class NotificationSettingsService {

    private final NotificationSettingRepository settings;
    private final NotificationPreferencesRepository preferences;
    private final Clock clock;

    @Transactional(readOnly = true)
    public NotificationSettingsView read(UUID userId) {
        Optional<NotificationPreferences> stored = preferences.findById(userId);
        Map<NotificationType, Boolean> chosen = new HashMap<>();
        settings.findByUserId(userId)
                .forEach(setting -> chosen.put(setting.type(), setting.enabled()));

        TreeMap<NotificationType, Boolean> answer = new TreeMap<>();
        for (NotificationType type : NotificationRules.optionalTypes()) {
            answer.put(type, chosen.getOrDefault(type, true));
        }
        return new NotificationSettingsView(
                stored.map(NotificationPreferences::optionalEnabled).orElse(true),
                stored.map(NotificationPreferences::digestMode).orElse(false),
                answer);
    }

    @Transactional
    public NotificationSettingsView update(UUID userId, NotificationSettingsPatch patch) {
        patch.types().forEach((type, enabled) -> {
            if (NotificationRules.isSecurity(type) && !Boolean.TRUE.equals(enabled)) {
                throw new BadRequestException(
                        ErrorCode.NOTIFICATION_TYPE_NOT_OPTIONAL,
                        type + " is a security notification and cannot be switched off");
            }
        });

        Instant now = clock.instant();
        if (patch.optionalEnabled() != null || patch.digestMode() != null) {
            NotificationPreferences stored = preferences.findById(userId)
                    .orElseGet(() -> new NotificationPreferences(userId, now));
            stored.update(
                    patch.optionalEnabled() == null ? stored.optionalEnabled() : patch.optionalEnabled(),
                    patch.digestMode() == null ? stored.digestMode() : patch.digestMode(),
                    now);
            preferences.save(stored);
        }
        patch.types().forEach((type, enabled) -> {
            NotificationSetting setting = settings.findByUserIdAndType(userId, type)
                    .orElseGet(() -> new NotificationSetting(userId, type, enabled, now));
            setting.set(enabled, now);
            settings.save(setting);
        });
        return read(userId);
    }

    /**
     * Whether this person wants to hear about this.
     *
     * <p>A security type is always yes, whatever is stored — the master switch does not reach it and
     * neither does a per-type row, because there is no way to create one.
     */
    @Transactional(readOnly = true)
    public boolean wants(UUID userId, NotificationType type) {
        if (NotificationRules.isSecurity(type)) {
            return true;
        }
        boolean masterOn = preferences.findById(userId)
                .map(NotificationPreferences::optionalEnabled)
                .orElse(true);
        if (!masterOn) {
            return false;
        }
        return settings.findByUserIdAndType(userId, type)
                .map(NotificationSetting::enabled)
                .orElse(true);
    }

    @Transactional(readOnly = true)
    public boolean digestMode(UUID userId) {
        return preferences.findById(userId)
                .map(NotificationPreferences::digestMode)
                .orElse(false);
    }

    /** docs/21 §21.1: an erased account loses its settings. The journal of what was sent stays. */
    @Transactional
    public int forget(UUID userId) {
        return settings.deleteByUserId(userId) + preferences.deleteByUserId(userId);
    }
}
