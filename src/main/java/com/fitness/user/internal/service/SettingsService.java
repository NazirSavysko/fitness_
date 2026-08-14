package com.fitness.user.internal.service;

import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.NotFoundException;
import com.fitness.user.internal.domain.LengthUnit;
import com.fitness.user.internal.domain.UserSettings;
import com.fitness.user.internal.domain.WeightUnit;
import com.fitness.user.internal.mapper.UserMapper;
import com.fitness.user.internal.repository.UserSettingsRepository;
import java.time.Clock;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SettingsService {

    private final CurrentUserProvider currentUserProvider;
    private final UserProvisioningService provisioningService;
    private final UserSettingsRepository settingsRepository;
    private final Clock clock;

    public SettingsService(
            CurrentUserProvider currentUserProvider,
            UserProvisioningService provisioningService,
            UserSettingsRepository settingsRepository,
            Clock clock
    ) {
        this.currentUserProvider = currentUserProvider;
        this.provisioningService = provisioningService;
        this.settingsRepository = settingsRepository;
        this.clock = clock;
    }

    @Transactional
    public SettingsView getCurrentSettings() {
        UUID userId = currentUserProvider.requireCurrentUser().userId();
        provisioningService.ensureProvisioned(userId);
        return UserMapper.toSettingsView(requireSettings(userId));
    }

    @Transactional
    public SettingsView patchCurrentSettings(SettingsPatch patch, long expectedVersion) {
        Objects.requireNonNull(patch, "patch");
        UUID userId = currentUserProvider.requireCurrentUser().userId();
        provisioningService.ensureProvisioned(userId);
        UserSettings settings = requireSettings(userId);
        VersionChecks.require(settings.version(), expectedVersion);

        String language = patch.language().present()
                ? UserRules.language(requirePatchValue(patch.language(), "language"))
                : settings.language();
        String timezone = patch.timezone().present()
                ? UserRules.timezone(requirePatchValue(patch.timezone(), "timezone"))
                : settings.timezone();
        WeightUnit weightUnit = patch.weightUnit().present()
                ? requirePatchValue(patch.weightUnit(), "weightUnit") : settings.weightUnit();
        LengthUnit lengthUnit = patch.lengthUnit().present()
                ? requirePatchValue(patch.lengthUnit(), "lengthUnit") : settings.lengthUnit();
        boolean sound = patch.restTimerSound().present()
                ? requirePatchValue(patch.restTimerSound(), "restTimerSound")
                : settings.restTimerSound();
        boolean vibrate = patch.restTimerVibrate().present()
                ? requirePatchValue(patch.restTimerVibrate(), "restTimerVibrate")
                : settings.restTimerVibrate();

        settings.update(language, timezone, weightUnit, lengthUnit, sound, vibrate, clock.instant());
        return UserMapper.toSettingsView(settingsRepository.saveAndFlush(settings));
    }

    private UserSettings requireSettings(UUID userId) {
        return settingsRepository.findById(userId).orElseThrow(() -> new NotFoundException(
                ErrorCode.USER_SETTINGS_NOT_FOUND,
                "User settings were not found"
        ));
    }

    private static <T> T requirePatchValue(PatchValue<T> patchValue, String fieldName) {
        T value = patchValue.value();
        if (value == null) {
            throw UserRules.validation(fieldName + " cannot be cleared");
        }
        return value;
    }
}
