package com.fitness.user.web;

import com.fitness.shared.error.BadRequestException;
import com.fitness.shared.error.ErrorCode;
import com.fitness.user.internal.service.SpecializationView;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

final class SpecializationCursor {

    private SpecializationCursor() {
    }

    static CursorPageResponse<SpecializationView> page(
            List<SpecializationView> sortedValues,
            @Nullable String cursor,
            int limit) {
        int start = cursor == null || cursor.isBlank() ? 0 : findStart(sortedValues, decode(cursor));
        int end = Math.min(sortedValues.size(), start + limit);
        List<SpecializationView> items = List.copyOf(sortedValues.subList(start, end));
        boolean hasMore = end < sortedValues.size();
        String nextCursor = hasMore && !items.isEmpty() ? encode(items.getLast()) : null;
        return new CursorPageResponse<>(items, nextCursor, hasMore, limit);
    }

    private static int findStart(List<SpecializationView> values, Key key) {
        for (int index = 0; index < values.size(); index++) {
            SpecializationView value = values.get(index);
            int comparison = Integer.compare(value.sortOrder(), key.sortOrder());
            if (comparison > 0 || comparison == 0 && value.id().compareTo(key.id()) > 0) {
                return index;
            }
        }
        return values.size();
    }

    private static String encode(SpecializationView value) {
        String raw = value.sortOrder() + ":" + value.id();
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    private static Key decode(String cursor) {
        try {
            String raw = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            int separator = raw.indexOf(':');
            if (separator <= 0 || separator == raw.length() - 1) {
                throw invalidCursor();
            }
            return new Key(
                    Integer.parseInt(raw.substring(0, separator)),
                    UUID.fromString(raw.substring(separator + 1))
            );
        } catch (IllegalArgumentException exception) {
            throw invalidCursor();
        }
    }

    private static BadRequestException invalidCursor() {
        return new BadRequestException(ErrorCode.INVALID_CURSOR, "The specialization cursor is invalid.");
    }

    private record Key(int sortOrder, UUID id) {
    }
}
