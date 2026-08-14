package com.fitness.shared.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

class SharedValidatorsTest {

    private static final Instant NOW = Instant.parse("2026-08-14T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    @Test
    void timezone_knownIanaId_acceptsIt_andRejectsOffsetsOrWhitespace() {
        TimezoneValidator validator = new TimezoneValidator();

        assertThat(validator.isValid(null, null)).isTrue();
        assertThat(validator.isValid("UTC", null)).isTrue();
        assertThat(validator.isValid("Europe/Kyiv", null)).isTrue();
        assertThat(validator.isValid("+02:00", null)).isFalse();
        assertThat(validator.isValid(" Europe/Kyiv", null)).isFalse();
        assertThat(validator.isValid("Moon/Sea_of_Tranquility", null)).isFalse();
    }

    @Test
    void languageTag_wellFormedBcp47_acceptsIt_andRejectsMalformedValues() {
        LanguageTagValidator validator = new LanguageTagValidator();

        assertThat(validator.isValid(null, null)).isTrue();
        assertThat(validator.isValid("en", null)).isTrue();
        assertThat(validator.isValid("uk-UA", null)).isTrue();
        assertThat(validator.isValid("", null)).isFalse();
        assertThat(validator.isValid("en--US", null)).isFalse();
        assertThat(validator.isValid(" uk-UA", null)).isFalse();
    }

    @Test
    void notFutureDate_atOrBeforeClock_acceptsIt_andRejectsFuture() {
        NotFutureLocalDateValidator dateValidator = new NotFutureLocalDateValidator(CLOCK);
        NotFutureInstantValidator instantValidator = new NotFutureInstantValidator(CLOCK);

        assertThat(dateValidator.isValid(null, null)).isTrue();
        assertThat(dateValidator.isValid(LocalDate.of(2026, 8, 14), null)).isTrue();
        assertThat(dateValidator.isValid(LocalDate.of(2026, 8, 15), null)).isFalse();
        assertThat(instantValidator.isValid(NOW, null)).isTrue();
        assertThat(instantValidator.isValid(NOW.minusSeconds(1), null)).isTrue();
        assertThat(instantValidator.isValid(NOW.plusNanos(1), null)).isFalse();
    }

    @Test
    void reasonableBirthDate_boundaryAges_areInclusive() {
        ReasonableBirthDateValidator validator = new ReasonableBirthDateValidator(CLOCK);
        validator.initialize(annotation(10, 120));
        LocalDate today = LocalDate.of(2026, 8, 14);

        assertThat(validator.isValid(null, null)).isTrue();
        assertThat(validator.isValid(today.minusYears(10), null)).isTrue();
        assertThat(validator.isValid(today.minusYears(120), null)).isTrue();
        assertThat(validator.isValid(today.minusYears(120).minusDays(1), null)).isTrue();
        assertThat(validator.isValid(today.minusYears(10).plusDays(1), null)).isFalse();
        assertThat(validator.isValid(today.minusYears(121), null)).isFalse();
    }

    @Test
    void reasonableBirthDate_invalidAnnotationRange_failsFast() {
        ReasonableBirthDateValidator validator = new ReasonableBirthDateValidator(CLOCK);

        assertThatThrownBy(() -> validator.initialize(annotation(20, 10)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static ReasonableBirthDate annotation(int minAge, int maxAge) {
        ReasonableBirthDate annotation = mock(ReasonableBirthDate.class);
        when(annotation.minAge()).thenReturn(minAge);
        when(annotation.maxAge()).thenReturn(maxAge);
        return annotation;
    }
}
