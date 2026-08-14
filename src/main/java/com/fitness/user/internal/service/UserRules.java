package com.fitness.user.internal.service;

import com.fitness.shared.error.BadRequestException;
import com.fitness.shared.error.ErrorCode;
import com.fitness.user.internal.domain.TrainerProfile;
import java.math.BigDecimal;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneId;
import java.util.IllformedLocaleException;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

final class UserRules {

    private static final BigDecimal MIN_HEIGHT_CM = new BigDecimal("50");
    private static final BigDecimal MAX_HEIGHT_CM = new BigDecimal("300");
    private static final BigDecimal MAX_WEIGHT_KG = new BigDecimal("500");

    private UserRules() {
    }

    static @Nullable String nullableText(
            @Nullable String value,
            int maximumLength,
            String fieldName
    ) {
        if (value == null) {
            return null;
        }
        String normalized = value.strip();
        if (normalized.isEmpty()) {
            return null;
        }
        if (normalized.length() > maximumLength) {
            throw validation(fieldName + " must be at most " + maximumLength + " characters");
        }
        return normalized;
    }

    static @Nullable LocalDate birthDate(@Nullable LocalDate value, LocalDate today) {
        if (value != null) {
            int age = Period.between(value, today).getYears();
            if (age < 10 || age > 120) {
                throw validation("birthDate must represent an age between 10 and 120");
            }
        }
        return value;
    }

    static @Nullable BigDecimal heightCm(@Nullable BigDecimal value) {
        if (value == null) {
            return null;
        }
        if (value.compareTo(MIN_HEIGHT_CM) < 0 || value.compareTo(MAX_HEIGHT_CM) > 0) {
            throw validation("heightCm must be between 50 and 300");
        }
        requireScale(value, 2, "heightCm");
        return value;
    }

    static BigDecimal weightKg(BigDecimal value) {
        if (value.compareTo(BigDecimal.ZERO) <= 0 || value.compareTo(MAX_WEIGHT_KG) > 0) {
            throw validation("weightKg must be greater than 0 and at most 500");
        }
        requireScale(value, 3, "weightKg");
        return value;
    }

    static Instant measuredAt(@Nullable Instant value, Instant now) {
        Instant result = value == null ? now : value;
        if (result.isAfter(now)) {
            throw validation("measuredAt must not be in the future");
        }
        return result;
    }

    static String language(String value) {
        String candidate = requiredText(value, 35, "language");
        try {
            String normalized = new Locale.Builder().setLanguageTag(candidate).build().toLanguageTag();
            if (normalized.equalsIgnoreCase("und")) {
                throw validation("language must be a well-formed BCP 47 language tag");
            }
            return normalized;
        } catch (IllformedLocaleException exception) {
            throw validation("language must be a well-formed BCP 47 language tag");
        }
    }

    static String timezone(String value) {
        String candidate = requiredText(value, 64, "timezone");
        try {
            return ZoneId.of(candidate).getId();
        } catch (DateTimeException exception) {
            throw validation("timezone must be a valid IANA time-zone id");
        }
    }

    static @Nullable Integer experienceYears(@Nullable Integer value) {
        if (value != null && (value < 0 || value > 80)) {
            throw validation("experienceYears must be between 0 and 80");
        }
        return value;
    }

    static TrainerProfile.LinkValue link(TrainerLinkCommand command) {
        String url = requiredText(command.url(), 2048, "links.url");
        try {
            URI uri = new URI(url);
            String scheme = uri.getScheme();
            if (!uri.isAbsolute() || uri.getHost() == null
                    || !("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))) {
                throw validation("links.url must be an absolute HTTP or HTTPS URL");
            }
        } catch (URISyntaxException exception) {
            throw validation("links.url must be a valid URL");
        }
        return new TrainerProfile.LinkValue(url, nullableText(command.title(), 120, "links.title"));
    }

    static String requiredText(String value, int maximumLength, String fieldName) {
        if (value == null) {
            throw validation(fieldName + " must not be null");
        }
        String normalized = value.strip();
        if (normalized.isEmpty()) {
            throw validation(fieldName + " must not be blank");
        }
        if (normalized.length() > maximumLength) {
            throw validation(fieldName + " must be at most " + maximumLength + " characters");
        }
        return normalized;
    }

    static BadRequestException validation(String detail) {
        return new BadRequestException(ErrorCode.VALIDATION_FAILED, detail);
    }

    private static void requireScale(BigDecimal value, int maximumScale, String fieldName) {
        if (Math.max(value.stripTrailingZeros().scale(), 0) > maximumScale) {
            throw validation(fieldName + " must have at most " + maximumScale + " decimal places");
        }
    }
}
