package com.fitness.chat.internal.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * The hottest endpoint in the application, written as one statement.
 *
 * <p>docs/10 §10.3 has every client polling this every sixty seconds whether or not the chat is
 * open. For a trainer with thirty clients that is thirty conversations examined, several times a
 * minute, for as long as they are logged in. A version of this that runs one query per conversation
 * works perfectly in development and is the thing that takes the database down.
 *
 * <p>Two properties make it cheap. It counts from the stored read pointer rather than working out
 * what "since they last looked" means, so each conversation is an index range on
 * {@code (conversation_id, created_at, id)} rather than a scan. And it returns only conversations
 * with something in them: a trainer whose clients are all quiet gets an empty array, which is the
 * common case by a wide margin.
 *
 * <p>The row comparison {@code (created_at, id) > (last_read_created_at, last_read_message_id)} is
 * the same total order the message cursor uses. Comparing timestamps alone would drop a message
 * that happened to share a microsecond with the pointer.
 */
@Component
@RequiredArgsConstructor
class UnreadQueries {

    private static final String SELECT = """
            SELECT c.id                AS conversation_id,
                   count(m.id)         AS unread,
                   max(m.created_at)   AS newest_at
              FROM chat_data.conversation c
              LEFT JOIN chat_data.message_read r
                     ON r.conversation_id = c.id
                    AND r.user_id = :userId
              JOIN chat_data.message m
                     ON m.conversation_id = c.id
                    AND m.sender_user_id <> :userId
                    AND m.is_deleted = FALSE
                    AND (r.last_read_created_at IS NULL
                         OR (m.created_at, m.id)
                            > (r.last_read_created_at, r.last_read_message_id))
             WHERE %s
             GROUP BY c.id
            HAVING count(m.id) > 0
             ORDER BY newest_at DESC
            """;

    /**
     * A person is a client in at most one conversation at a time but keeps every past one
     * (docs/10 §10.2), and may be a trainer in any number. Both halves are the same query.
     */
    private static final String AS_CLIENT_ONLY = SELECT.formatted("c.client_user_id = :userId");

    private static final String AS_CLIENT_OR_LIVE_TRAINER = SELECT.formatted("""
            c.client_user_id = :userId
                OR (c.trainer_user_id = :userId AND c.client_user_id IN (:liveClientIds))""");

    private final EntityManager entityManager;

    /**
     * @param liveClientIds the clients this caller is currently coaching, active or suspended.
     *                      Conversations with anybody else are theirs no longer (docs/10 §10.2) and
     *                      must not even be counted, or an ended collaboration would keep pinging.
     */
    List<UnreadCount> unreadFor(UUID userId, Collection<UUID> liveClientIds) {
        Query query = liveClientIds.isEmpty()
                ? entityManager.createNativeQuery(AS_CLIENT_ONLY)
                : entityManager.createNativeQuery(AS_CLIENT_OR_LIVE_TRAINER)
                        .setParameter("liveClientIds", liveClientIds);
        query.setParameter("userId", userId);

        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();
        List<UnreadCount> unread = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            unread.add(new UnreadCount(uuid(row[0]), ((Number) row[1]).intValue(), instant(row[2])));
        }
        return List.copyOf(unread);
    }

    private static UUID uuid(Object value) {
        return switch (value) {
            case UUID id -> id;
            case String text -> UUID.fromString(text);
            default -> throw new IllegalStateException("Unexpected identifier column: " + value);
        };
    }

    private static @Nullable Instant instant(@Nullable Object value) {
        return switch (value) {
            case null -> null;
            case Instant instant -> instant;
            case java.sql.Timestamp timestamp -> timestamp.toInstant();
            case java.time.OffsetDateTime offset -> offset.toInstant();
            default -> throw new IllegalStateException("Unexpected timestamp column: " + value);
        };
    }
}
