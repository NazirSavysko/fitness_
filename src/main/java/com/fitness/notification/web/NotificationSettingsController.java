package com.fitness.notification.web;

import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.notification.internal.domain.NotificationType;
import com.fitness.notification.internal.service.NotificationSettingsPatch;
import com.fitness.notification.internal.service.NotificationSettingsService;
import com.fitness.notification.internal.service.NotificationSettingsView;
import com.fitness.notification.web.dto.NotificationSettingsRequest;
import com.fitness.notification.web.dto.NotificationSettingsResponse;
import com.fitness.shared.error.BadRequestException;
import com.fitness.shared.error.ErrorCode;
import jakarta.validation.Valid;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The settings screen of docs/12 §12.2, and the only endpoint this module has.
 *
 * <p>No {@code If-Match}. docs/03 §3.7 asks for the version on an endpoint that replaces a resource
 * the client read first; this one carries independent switches and applies only what it was given,
 * so two screens changing two different switches is not a lost update.
 */
@RestController
@RequestMapping("/api/{version}/me/notification-settings")
@RequiredArgsConstructor
public class NotificationSettingsController {

    private final NotificationSettingsService settings;
    private final CurrentUserProvider currentUser;

    @GetMapping(version = "1")
    public NotificationSettingsResponse get() {
        return toResponse(settings.read(currentUser.requireCurrentUser().userId()));
    }

    @PatchMapping(version = "1")
    public NotificationSettingsResponse patch(@Valid @RequestBody NotificationSettingsRequest request) {
        NotificationSettingsPatch patch = new NotificationSettingsPatch(
                request.optionalEnabled(),
                request.digestMode(),
                parse(request.types()));
        return toResponse(settings.update(currentUser.requireCurrentUser().userId(), patch));
    }

    private static Map<NotificationType, Boolean> parse(@Nullable Map<String, Boolean> types) {
        if (types == null) {
            return Map.of();
        }
        Map<NotificationType, Boolean> parsed = new EnumMap<>(NotificationType.class);
        types.forEach((name, enabled) -> parsed.put(toType(name), enabled));
        return parsed;
    }

    private static NotificationType toType(String name) {
        try {
            return NotificationType.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException unknown) {
            throw new BadRequestException(
                    ErrorCode.VALIDATION_FAILED, "'" + name + "' is not a notification type");
        }
    }

    private static NotificationSettingsResponse toResponse(NotificationSettingsView view) {
        TreeMap<String, Boolean> types = new TreeMap<>();
        view.types().forEach((type, enabled) -> types.put(type.name(), enabled));
        return new NotificationSettingsResponse(view.optionalEnabled(), view.digestMode(), types);
    }
}
