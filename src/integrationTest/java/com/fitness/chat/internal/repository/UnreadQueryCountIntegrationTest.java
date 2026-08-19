package com.fitness.chat.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.fitness.FitnessApplication;
import com.fitness.chat.internal.domain.Conversation;
import com.fitness.chat.internal.domain.Message;
import com.fitness.chat.internal.domain.MessageRead;
import com.fitness.chat.internal.domain.ReferenceType;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * The endpoint docs/10 §10.3 has every client polling every sixty seconds, measured rather than
 * assumed.
 *
 * <p>A version of the unread count that runs one query per conversation is indistinguishable from
 * this one in a unit test and in development, and takes the database down at thirty clients. So the
 * statement count is asserted, and so is the plan: an index scan over
 * {@code (conversation_id, created_at, id)} rather than a walk of the message table.
 */
@SpringBootTest(
        classes = FitnessApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = {
                "app.auth.private-key-path=classpath:does-not-exist.pem",
                "app.auth.public-key-path=classpath:does-not-exist.pem",
                "spring.jpa.properties.hibernate.generate_statistics=true"
        }
)
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class UnreadQueryCountIntegrationTest {

    private static final int CONVERSATIONS = 30;
    private static final int MESSAGES_EACH = 10;
    private static final Instant START = Instant.parse("2026-08-10T09:00:00Z");
    private static final UUID TRAINER = UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17.10-alpine")
            .withDatabaseName("fitness")
            .withUsername("fitness")
            .withPassword("fitness-test-password");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.docker.compose.enabled", () -> false);
    }

    @Autowired
    private ChatStore store;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private List<UUID> clientIds;
    private UUID firstConversationId;
    private List<Message> firstConversationMessages;

    @BeforeEach
    void thirtyConversationsWithTenMessagesEach() {
        clientIds = new ArrayList<>(CONVERSATIONS);
        for (int index = 0; index < CONVERSATIONS; index++) {
            UUID clientId = UUID.randomUUID();
            clientIds.add(clientId);
            Conversation conversation = store.save(Conversation.between(TRAINER, clientId, START));
            List<Message> written = new ArrayList<>(MESSAGES_EACH);
            for (int position = 0; position < MESSAGES_EACH; position++) {
                written.add(store.save(Message.send(
                        conversation, clientId, "Message " + position, null,
                        ReferenceType.NONE, null, List.of(),
                        START.plus(Duration.ofMinutes(position)))));
            }
            if (index == 0) {
                firstConversationId = conversation.getId();
                firstConversationMessages = written;
            }
        }
        entityManager.flush();
        entityManager.clear();
    }

    @Test
    void unreadForThirtyConversationsIsOneQuery() {
        Statistics statistics = statistics();
        statistics.clear();

        List<UnreadCount> unread = store.unreadFor(TRAINER, clientIds);

        assertThat(unread).hasSize(CONVERSATIONS);
        assertThat(unread).allSatisfy(row -> assertThat(row.unreadCount()).isEqualTo(MESSAGES_EACH));
        assertThat(statistics.getPrepareStatementCount())
                .as("one statement however many conversations the caller is party to")
                .isEqualTo(1);
    }

    /** The plan the count depends on. A sequential scan here is the failure this test exists for. */
    @Test
    void theUnreadCountIsAnIndexScanRatherThanATableScan() {
        // The fixture is three hundred messages, and on three hundred rows PostgreSQL is right to
        // read the table: an index would be slower and the planner knows it. Asserting the plan it
        // chooses at this size therefore asserts nothing about production, and fails here for a
        // reason that is not a defect.
        //
        // What matters — and what this now checks — is that an index *covers* the query, so the
        // planner has the option once the table is worth indexing. Taking the sequential scan away
        // is how you ask that question.
        entityManager.createNativeQuery("SET LOCAL enable_seqscan = off").executeUpdate();
        String plan = explainUnread();

        assertThat(plan.toLowerCase(Locale.ROOT))
                .as("query plan:%n%s", plan)
                .doesNotContain("seq scan on message");
        assertThat(plan.toLowerCase(Locale.ROOT)).contains("index");
    }

    /** Conversations with nothing new are absent, which for most people most of the time is all of them. */
    @Test
    void aConversationWithNothingUnreadIsNotReturned() {
        Message newest = firstConversationMessages.getLast();
        store.save(new MessageRead(firstConversationId, TRAINER, newest, START));
        entityManager.flush();
        entityManager.clear();

        List<UnreadCount> unread = store.unreadFor(TRAINER, clientIds);

        assertThat(unread).hasSize(CONVERSATIONS - 1);
        assertThat(unread).noneSatisfy(row ->
                assertThat(row.conversationId()).isEqualTo(firstConversationId));
    }

    @Test
    void movingTheReadPointerReducesTheCountExactly() {
        Message fourth = firstConversationMessages.get(3);
        store.save(new MessageRead(firstConversationId, TRAINER, fourth, START));
        entityManager.flush();
        entityManager.clear();

        UnreadCount row = store.unreadFor(TRAINER, clientIds).stream()
                .filter(candidate -> candidate.conversationId().equals(firstConversationId))
                .findFirst()
                .orElseThrow();

        assertThat(row.unreadCount()).isEqualTo(MESSAGES_EACH - 4);
    }

    /** Your own messages are never unread to you. */
    @Test
    void thePersonsOwnMessagesDoNotCountAgainstThem() {
        UUID clientId = clientIds.getFirst();

        List<UnreadCount> asTheClient = store.unreadFor(clientId, List.of());

        assertThat(asTheClient).isEmpty();
    }

    /**
     * The cursor property that matters: everything after it, in order, nothing repeated and nothing
     * skipped — including across a page boundary.
     */
    @Test
    void theCursorReturnsExactlyTheMessagesAfterItAcrossPages() {
        Message cursor = firstConversationMessages.get(2);

        List<Message> firstPage = store.messagesAfter(firstConversationId, cursor, 4);
        List<Message> secondPage = store.messagesAfter(firstConversationId, firstPage.getLast(), 4);

        assertThat(firstPage).extracting(Message::getId)
                .containsExactly(ids(firstConversationMessages.subList(3, 7)));
        assertThat(secondPage).extracting(Message::getId)
                .containsExactly(ids(firstConversationMessages.subList(7, 10)));
        assertThat(firstPage).doesNotContainAnyElementsOf(secondPage);
    }

    /**
     * Two messages in the same conversation sharing a timestamp is the case a timestamp-only cursor
     * silently drops. The order is {@code (created_at, id)}, so the pair is unique and total.
     */
    @Test
    void messagesSharingATimestampAreStillOrderedAndNeitherIsLost() {
        Conversation conversation = store.findConversation(firstConversationId).orElseThrow();
        Instant sameInstant = START.plus(Duration.ofHours(1));
        Message first = store.save(Message.send(
                conversation, TRAINER, "Same instant A", null,
                ReferenceType.NONE, null, List.of(), sameInstant));
        Message second = store.save(Message.send(
                conversation, TRAINER, "Same instant B", null,
                ReferenceType.NONE, null, List.of(), sameInstant));
        entityManager.flush();
        entityManager.clear();

        List<Message> after = store.messagesAfter(
                firstConversationId, firstConversationMessages.getLast(), 10);

        assertThat(after).extracting(Message::getId)
                .containsExactlyInAnyOrder(first.getId(), second.getId());
        // Whichever identifier sorts lower comes first, and walking from it finds the other.
        //
        // "Lower" has to mean what PostgreSQL means. UUID.compareTo compares the halves as signed
        // longs; PostgreSQL compares the sixteen bytes unsigned. The two disagree for every pair
        // whose high bit differs, which is about half of all pairs — so using compareTo here made
        // this test fail on roughly every other run, depending on the identifiers it happened to
        // generate.
        Message lower = comparesLowerInPostgres(first.getId(), second.getId()) ? first : second;
        Message higher = lower.equals(first) ? second : first;
        assertThat(after.getFirst().getId()).isEqualTo(lower.getId());
        assertThat(store.messagesAfter(firstConversationId, lower, 10))
                .extracting(Message::getId)
                .containsExactly(higher.getId());
    }

    /** PostgreSQL's {@code uuid} ordering: sixteen bytes, unsigned, most significant first. */
    private static boolean comparesLowerInPostgres(UUID left, UUID right) {
        int high = Long.compareUnsigned(left.getMostSignificantBits(), right.getMostSignificantBits());
        return high != 0
                ? high < 0
                : Long.compareUnsigned(left.getLeastSignificantBits(), right.getLeastSignificantBits()) < 0;
    }

    private String explainUnread() {
        String sql = """
                EXPLAIN
                SELECT c.id, count(m.id), max(m.created_at)
                  FROM chat_data.conversation c
                  LEFT JOIN chat_data.message_read r
                         ON r.conversation_id = c.id AND r.user_id = ?1
                  JOIN chat_data.message m
                         ON m.conversation_id = c.id
                        AND m.sender_user_id <> ?1
                        AND m.is_deleted = FALSE
                        AND (r.last_read_created_at IS NULL
                             OR (m.created_at, m.id)
                                > (r.last_read_created_at, r.last_read_message_id))
                 WHERE c.trainer_user_id = ?1
                 GROUP BY c.id
                """;
        @SuppressWarnings("unchecked")
        List<Object> lines = entityManager.createNativeQuery(sql)
                .setParameter(1, TRAINER)
                .getResultList();
        return String.join(System.lineSeparator(), lines.stream().map(String::valueOf).toList());
    }

    private static UUID[] ids(List<Message> messages) {
        return messages.stream().map(Message::getId).toArray(UUID[]::new);
    }

    private Statistics statistics() {
        return entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
    }
}
