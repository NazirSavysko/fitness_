package com.fitness.user.web;

import java.util.List;
import org.jspecify.annotations.Nullable;

public record CursorPageResponse<T>(
        List<T> items,
        @Nullable String nextCursor,
        boolean hasMore,
        int limit
) {

    public CursorPageResponse {
        items = List.copyOf(items);
    }
}
