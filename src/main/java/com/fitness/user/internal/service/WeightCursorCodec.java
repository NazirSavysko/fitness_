package com.fitness.user.internal.service;

import com.fitness.shared.error.BadRequestException;
import com.fitness.shared.error.ErrorCode;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

final class WeightCursorCodec {

    private WeightCursorCodec() {
    }

    static String encode(WeightCursor cursor) {
        String raw = cursor.measuredAt().getEpochSecond()
                + ":" + cursor.measuredAt().getNano()
                + ":" + cursor.id();
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    static WeightCursor decode(String encoded) {
        try {
            String raw = new String(
                    Base64.getUrlDecoder().decode(encoded), StandardCharsets.UTF_8);
            String[] parts = raw.split(":", 3);
            if (parts.length != 3) {
                throw invalidCursor();
            }
            long epochSecond = Long.parseLong(parts[0]);
            int nano = Integer.parseInt(parts[1]);
            return new WeightCursor(Instant.ofEpochSecond(epochSecond, nano), UUID.fromString(parts[2]));
        } catch (IllegalArgumentException | DateTimeException exception) {
            throw invalidCursor();
        }
    }

    private static BadRequestException invalidCursor() {
        return new BadRequestException(
                ErrorCode.INVALID_WEIGHT_CURSOR,
                "The weight-history cursor is invalid"
        );
    }

    record WeightCursor(Instant measuredAt, UUID id) {
    }
}
