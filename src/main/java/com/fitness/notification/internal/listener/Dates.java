package com.fitness.notification.internal.listener;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import org.jspecify.annotations.Nullable;

/**
 * Dates as they appear in an email.
 *
 * <p>UTC, because that is the only timezone this module knows. The recipient's timezone lives in
 * {@code user} settings beside their language, and reading it here would widen the one dependency
 * docs/12 §12.4 allows for the sake of shifting a date by a few hours. Worth revisiting when
 * somebody complains; not worth guessing at now.
 */
final class Dates {

    private static final DateTimeFormatter DAY =
            DateTimeFormatter.ISO_LOCAL_DATE.withZone(ZoneOffset.UTC);

    private Dates() {
    }

    static String day(Instant instant) {
        return DAY.format(instant);
    }

    /**
     * A dash where there is no date. Not a word: a sentence written in Java would be a sentence
     * that never gets translated, which is exactly what docs/12 §12.4 keeps out of the code.
     */
    static String dayOrDash(@Nullable Instant instant) {
        return instant == null ? "\u2014" : day(instant);
    }
}
