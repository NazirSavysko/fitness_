package com.fitness.user.internal.service;

import java.util.List;
import org.jspecify.annotations.Nullable;

public record WeightPage(
        List<WeightEntryView> entries,
        @Nullable String nextCursor,
        boolean hasMore
) {
    public WeightPage {
        entries = List.copyOf(entries);
    }
}
