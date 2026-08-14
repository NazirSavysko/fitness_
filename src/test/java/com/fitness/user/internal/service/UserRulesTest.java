package com.fitness.user.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.fitness.shared.error.BadRequestException;
import com.fitness.shared.error.ErrorCode;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class UserRulesTest {

    @Test
    void acceptsAndPreservesDatabaseBoundaryValues() {
        assertThat(UserRules.heightCm(new BigDecimal("50.00")))
                .isEqualByComparingTo("50.00");
        assertThat(UserRules.heightCm(new BigDecimal("300")))
                .isEqualByComparingTo("300");
        assertThat(UserRules.weightKg(new BigDecimal("0.001")))
                .isEqualByComparingTo("0.001");
        assertThat(UserRules.weightKg(new BigDecimal("500.000")))
                .isEqualByComparingTo("500.000");
        assertThat(UserRules.experienceYears(0)).isZero();
        assertThat(UserRules.experienceYears(80)).isEqualTo(80);
    }

    @Test
    void rejectsValuesThatWouldViolateDatabaseRangesOrPrecision() {
        assertValidation(() -> UserRules.heightCm(new BigDecimal("49.99")));
        assertValidation(() -> UserRules.heightCm(new BigDecimal("300.01")));
        assertValidation(() -> UserRules.heightCm(new BigDecimal("180.001")));
        assertValidation(() -> UserRules.weightKg(BigDecimal.ZERO));
        assertValidation(() -> UserRules.weightKg(new BigDecimal("500.001")));
        assertValidation(() -> UserRules.weightKg(new BigDecimal("80.0001")));
        assertValidation(() -> UserRules.experienceYears(-1));
        assertValidation(() -> UserRules.experienceYears(81));
    }

    @Test
    void validatesDatesLanguageAndTimezone() {
        LocalDate today = LocalDate.of(2026, 8, 14);
        assertValidation(() -> UserRules.birthDate(today.minusYears(9), today));
        assertThat(UserRules.birthDate(today.minusYears(10), today))
                .isEqualTo(today.minusYears(10));
        assertThat(UserRules.birthDate(today.minusYears(120), today))
                .isEqualTo(today.minusYears(120));
        assertValidation(() -> UserRules.birthDate(today.minusYears(121), today));

        assertThat(UserRules.language(" en-US ")).isEqualTo("en-US");
        assertValidation(() -> UserRules.language("not_a_language"));
        assertThat(UserRules.timezone("Europe/Kyiv")).isEqualTo("Europe/Kyiv");
        assertValidation(() -> UserRules.timezone("Mars/Olympus"));
        assertValidation(() -> UserRules.timezone("bad!zone"));

        Instant now = Instant.parse("2026-08-14T12:00:00Z");
        assertThat(UserRules.measuredAt(null, now)).isEqualTo(now);
        assertValidation(() -> UserRules.measuredAt(now.plusSeconds(1), now));
    }

    @Test
    void normalizesNullableTextAndValidatesTrainerLinks() {
        assertThat(UserRules.nullableText("  Ada  ", 10, "name")).isEqualTo("Ada");
        assertThat(UserRules.nullableText("   ", 10, "name")).isNull();
        assertValidation(() -> UserRules.nullableText("too long", 3, "name"));

        assertThat(UserRules.link(new TrainerLinkCommand("https://example.com/a", " Site ")))
                .satisfies(link -> {
                    assertThat(link.url()).isEqualTo("https://example.com/a");
                    assertThat(link.title()).isEqualTo("Site");
                });
        assertValidation(() -> UserRules.link(new TrainerLinkCommand("ftp://example.com", null)));
        assertValidation(() -> UserRules.link(new TrainerLinkCommand("/relative", null)));
    }

    private static void assertValidation(Runnable action) {
        BadRequestException exception = catchThrowableOfType(action::run, BadRequestException.class);
        assertThat(exception.code()).isEqualTo(ErrorCode.VALIDATION_FAILED);
    }
}
