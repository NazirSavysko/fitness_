package com.fitness.chat.internal.repository;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** One row of the unread query: a conversation with something in it the caller has not seen. */
public record UnreadCount(UUID conversationId, int unreadCount, @Nullable Instant newestMessageAt) {
}
