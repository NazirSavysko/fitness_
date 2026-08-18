package com.fitness.shared.web;

import java.util.List;
import org.springframework.data.domain.Page;

/** docs/31 item 46: every list is served a page at a time. */
public record PageResponse<T>(
        List<T> items,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean hasNext
) {

    public PageResponse {
        items = List.copyOf(items);
    }

    public static <T> PageResponse<T> from(Page<T> source) {
        return new PageResponse<>(
                source.getContent(),
                source.getNumber(),
                source.getSize(),
                source.getTotalElements(),
                source.getTotalPages(),
                source.hasNext()
        );
    }

    /**
     * A page over a list already held in memory. For reference data small enough that fetching it
     * whole is cheaper than paging it in the database, but which is still served in the one envelope
     * every list uses — a client should not need a second code path for a short list.
     */
    public static <T> PageResponse<T> of(List<T> all, int page, int size) {
        int from = Math.min(page * size, all.size());
        int to = Math.min(from + size, all.size());
        int totalPages = size == 0 ? 0 : (int) Math.ceil((double) all.size() / size);
        return new PageResponse<>(
                all.subList(from, to),
                page,
                size,
                all.size(),
                totalPages,
                to < all.size()
        );
    }
}
