package com.fitness.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.fitness.auth.internal.service.AccountDeletionService;
import com.fitness.auth.internal.service.AccountPurgeJob;
import com.fitness.auth.internal.service.AccountRegistrationService;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * The deliverable of the account-deletion chain: an account is deleted and <em>every</em> module's
 * data is gone.
 *
 * <p>docs/21 §21.1 spreads deletion across seven modules, none of which may touch another's tables.
 * That design is only as good as the guarantee that every module actually reacts — and the failure
 * mode is silent. A module that forgets its handler leaves a person's data behind for ever and
 * nothing anywhere reports a problem. Per-module unit tests cannot catch it, because the thing that
 * breaks is the wiring between them. Only a test that deletes a real account against a real database
 * and then goes looking for leftovers can.
 *
 * <p>It also pins the half people get wrong in the other direction: the request itself must destroy
 * nothing. Thirty days of reversibility is the feature (docs/03 §3.2).
 *
 * <p><strong>Adding a module that stores personal data means adding a case here.</strong> That is the
 * checklist item docs/21 §21.1 asks for, expressed as a test rather than as a promise.
 *
 * <p>Requires Docker. The class is skipped without it rather than failing the build; see the README.
 */
@SpringBootTest(properties = "app.auth.dev-auto-verify-email=true")
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
@DisplayName("Deleting an account erases it from every module")
class AccountDeletionIntegrationTest {

    /** docs/23 §23.2 seeds this one; an exercise needs a real primary muscle group. */
    private static final UUID CHEST = UUID.fromString("10000000-0000-7000-8000-000000000001");

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Autowired
    AccountRegistrationService registrations;
    @Autowired
    AccountDeletionService deletions;
    @Autowired
    AccountPurgeJob purgeJob;
    @Autowired
    com.fitness.user.internal.service.UserProvisioningService provisioning;
    @Autowired
    JdbcTemplate jdbc;

    @Test
    void requestingDeletionEndsCollaborationsButDestroysNothing() {
        UUID clientId = registerAccount();
        UUID trainerId = registerAccount();
        seedEveryModule(clientId);
        UUID relationId = seedActiveRelation(trainerId, clientId);

        deletions.requestDeletion(clientId);

        assertThat(status(clientId)).isEqualTo("DELETION_REQUESTED");
        // docs/21 §21.1 step 3: coaching ends the collaboration at request time, not at erasure.
        eventually(() -> assertThat(relationStatus(relationId)).isEqualTo("ENDED"));
        // Everything else survives: the whole point of the grace period.
        assertThat(rowsAcrossEveryModule(clientId)).allSatisfy(
                (table, count) -> assertThat(count).as("%s survives the request", table).isPositive());
    }

    @Test
    void theGracePeriodMustExpireBeforeAnythingIsErased() {
        UUID clientId = registerAccount();
        seedEveryModule(clientId);
        deletions.requestDeletion(clientId);

        int erased = purgeJob.purgeExpiredAccounts();

        assertThat(erased).isZero();
        assertThat(status(clientId)).isEqualTo("DELETION_REQUESTED");
        assertThat(rowsAcrossEveryModule(clientId)).allSatisfy(
                (table, count) -> assertThat(count).as("%s is untouched", table).isPositive());
    }

    @Test
    void onceTheGracePeriodExpiresEveryModuleDropsItsData() {
        UUID clientId = registerAccount();
        seedEveryModule(clientId);
        deletions.requestDeletion(clientId);
        backdateRequestBeyondTheGracePeriod(clientId);

        int erased = purgeJob.purgeExpiredAccounts();

        assertThat(erased).isEqualTo(1);
        assertThat(status(clientId)).isEqualTo("DELETED");
        eventually(() -> assertThat(rowsAcrossEveryModule(clientId)).allSatisfy(
                (table, count) -> assertThat(count).as("%s still holds data", table).isZero()));
    }

    /**
     * docs/21 §21.1, the chat row of the table: the conversation keeps a "user deleted" marker.
     *
     * <p>The other person is owed a history they can still read. Dropping the conversation would
     * renumber it under them; dropping nothing would leave the deleted person's words in it. What
     * survives is the shape of the exchange and a date saying one side is gone.
     */
    @Test
    void chatKeepsTheConversationAndTheMarkerButNotTheWords() {
        UUID clientId = registerAccount();
        seedEveryModule(clientId);
        deletions.requestDeletion(clientId);
        backdateRequestBeyondTheGracePeriod(clientId);

        purgeJob.purgeExpiredAccounts();

        UUID conversationId = conversationsOf.get(clientId);
        eventually(() -> {
            assertThat(liveMessagesOf(clientId)).isZero();
            assertThat(jdbc.queryForObject(
                    "SELECT count(*) FROM chat_data.conversation WHERE id = ?",
                    Integer.class, conversationId))
                    .as("the conversation itself survives for the other party")
                    .isEqualTo(1);
            assertThat(jdbc.queryForObject(
                    "SELECT client_deleted_at FROM chat_data.conversation WHERE id = ?",
                    java.sql.Timestamp.class, conversationId))
                    .as("and it says which side is gone")
                    .isNotNull();
            assertThat(jdbc.queryForObject(
                    "SELECT count(*) FROM chat_data.message "
                            + "WHERE sender_user_id = ? AND body IS NOT NULL",
                    Integer.class, clientId))
                    .as("no words of the deleted person are left")
                    .isZero();
        });
    }

    /** Running the job twice must not re-announce the erasure and ask everyone to delete again. */
    @Test
    void theJobIsIdempotent() {
        UUID clientId = registerAccount();
        seedEveryModule(clientId);
        deletions.requestDeletion(clientId);
        backdateRequestBeyondTheGracePeriod(clientId);

        assertThat(purgeJob.purgeExpiredAccounts()).isEqualTo(1);
        assertThat(purgeJob.purgeExpiredAccounts()).isZero();
        assertThat(status(clientId)).isEqualTo("DELETED");
    }

    /**
     * docs/21 §21.1: a personal exercise that reached somebody else's history is kept and marked, not
     * deleted. Deleting it would tear rows out of a person who is still using the product.
     */
    @Test
    void aPersonalExerciseSomebodyElseRecordedIsKeptAndMarked() {
        UUID authorId = registerAccount();
        UUID otherPersonId = registerAccount();
        UUID unusedExercise = seedPersonalExercise(authorId, "Author's unused press");
        UUID recordedExercise = seedPersonalExercise(authorId, "Author's recorded press");
        seedRecordedSessionUsing(otherPersonId, recordedExercise);

        deletions.requestDeletion(authorId);
        backdateRequestBeyondTheGracePeriod(authorId);
        purgeJob.purgeExpiredAccounts();

        eventually(() -> {
            assertThat(exerciseExists(unusedExercise)).as("unused exercise is deleted").isFalse();
            assertThat(exerciseExists(recordedExercise)).as("recorded exercise survives").isTrue();
            assertThat(jdbc.queryForObject("""
                    SELECT author_deleted AND is_hidden
                      FROM exercise_data.exercise WHERE id = ?
                    """, Boolean.class, recordedExercise))
                    .as("it is marked author-deleted and hidden")
                    .isTrue();
        });
        // The other person's history is intact.
        assertThat(count("workout_data.workout_session", "user_id", otherPersonId)).isEqualTo(1);
    }

    // --- seeding -------------------------------------------------------------------------------

    private UUID registerAccount() {
        return registrations.register(
                "person-" + UUID.randomUUID() + "@fitness.test", "a-long-enough-passphrase").id();
    }

    /** One row in every table an erased account is supposed to lose. */
    private void seedEveryModule(UUID userId) {
        // AccountRegisteredListener provisions the profile from the event (docs/27 §27.10), but this
        // test creates its accounts directly rather than through registration. Calling the same
        // idempotent operation is how a first request would find the profile either way.
        provisioning.ensureProvisioned(userId);
        assertThat(count("user_data.user_profile", "id", userId)).isEqualTo(1);
        jdbc.update("""
                INSERT INTO user_data.user_settings (user_id, language, timezone, updated_at)
                VALUES (?, 'en', 'Europe/Kyiv', now())
                ON CONFLICT (user_id) DO NOTHING
                """, userId);
        jdbc.update("""
                INSERT INTO user_data.user_weight_measurement (id, user_id, weight_kg, measured_at, created_at)
                VALUES (?, ?, 82.5, now(), now())
                """, UUID.randomUUID(), userId);

        jdbc.update("""
                INSERT INTO plan_data.training_plan
                    (id, owner_user_id, author_user_id, name, kind, status, created_at, updated_at)
                VALUES (?, ?, ?, 'Upper-lower', 'PERSONAL', 'ACTIVE', now(), now())
                """, UUID.randomUUID(), userId, userId);

        UUID exerciseId = seedPersonalExercise(userId, "Personal press " + UUID.randomUUID());
        jdbc.update("""
                INSERT INTO exercise_data.exercise_favorite (user_id, exercise_id, created_at)
                VALUES (?, ?, now())
                """, userId, exerciseId);
        jdbc.update("""
                INSERT INTO exercise_data.exercise_submission
                    (id, exercise_id, author_user_id, status, created_at, updated_at)
                VALUES (?, ?, ?, 'PENDING', now(), now())
                """, UUID.randomUUID(), exerciseId, userId);

        // docs/11 §11.6: an erased account keeps no files. An uploaded video is the case that
        // matters — a pending upload would be swept by the abandoned-upload job anyway, so it would
        // not prove the deletion chain reached this module.
        jdbc.update("""
                INSERT INTO media_data.media_file
                    (id, owner_user_id, purpose, storage_key, content_type, size_bytes,
                     duration_sec, status, created_at, uploaded_at, version)
                VALUES (?, ?, 'WORKOUT_VIDEO', ?, 'video/mp4', 1024, 30, 'UPLOADED', now(), now(), 0)
                """, UUID.randomUUID(), userId, "media/" + userId + "/" + UUID.randomUUID());

        // A conversation with a message this person sent. The trainer on the other side is somebody
        // else, which is the whole point: docs/21 §21.1 owes them a readable history afterwards.
        seedConversationWith(userId);

        // The session records a catalogue exercise, deliberately not the person's own one: their
        // personal exercise has to be unused so that deletion is the expected outcome for it. The
        // keep-and-mark path has a test of its own.
        UUID catalogueExercise = UUID.randomUUID();
        seedRecordedSessionUsing(userId, catalogueExercise);
        jdbc.update("""
                INSERT INTO workout_data.personal_record
                    (id, user_id, exercise_id, record_type, value, achieved_at)
                VALUES (?, ?, ?, 'MAX_WEIGHT', 100.00, now())
                """, UUID.randomUUID(), userId, catalogueExercise);
    }

    private UUID seedPersonalExercise(UUID ownerUserId, String name) {
        UUID exerciseId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO exercise_data.exercise
                    (id, base_language, name, primary_muscle_id, measurement_type,
                     is_custom, owner_user_id, is_hidden, created_at, updated_at)
                VALUES (?, 'en', ?, ?, 'WEIGHT_REPS', TRUE, ?, FALSE, now(), now())
                """, exerciseId, name, CHEST, ownerUserId);
        return exerciseId;
    }

    /**
     * A finished session that records the given exercise, which is what makes
     * {@code ExerciseUsagePort} answer "in use".
     */
    private void seedRecordedSessionUsing(UUID userId, UUID exerciseId) {
        UUID sessionId = UUID.randomUUID();
        UUID blockId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO workout_data.workout_session
                    (id, user_id, day_name, status, started_at, finished_at,
                     user_timezone, workout_date, created_at, updated_at)
                VALUES (?, ?, 'Day A', 'COMPLETED', now() - interval '2 hours', now(),
                        'Europe/Kyiv', current_date, now(), now())
                """, sessionId, userId);
        jdbc.update("""
                INSERT INTO workout_data.workout_block
                    (id, session_id, type, order_index, planned_rounds, completed_rounds)
                VALUES (?, ?, 'SINGLE', 0, 3, 3)
                """, blockId, sessionId);
        jdbc.update("""
                INSERT INTO workout_data.workout_exercise
                    (id, workout_block_id, exercise_id, exercise_name, measurement_type, order_index)
                VALUES (?, ?, ?, 'Personal press', 'WEIGHT_REPS', 0)
                """, UUID.randomUUID(), blockId, exerciseId);
    }

    /**
     * Backdated on purpose. The row's {@code created_at} comes from the database clock while the
     * application writes {@code ended_at} from its own, and {@code coaching_relation} has a check
     * constraint that orders the two. Seeding with {@code now()} makes the test fail whenever the
     * container's clock runs even slightly ahead of the host's.
     */
    private UUID seedActiveRelation(UUID trainerId, UUID clientId) {
        UUID relationId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO coaching_data.coaching_relation
                    (id, trainer_user_id, client_user_id, status, requested_by,
                     created_at, started_at, updated_at)
                VALUES (?, ?, ?, 'ACTIVE', 'CLIENT',
                        now() - interval '1 day', now() - interval '1 day',
                        now() - interval '1 day')
                """, relationId, trainerId, clientId);
        return relationId;
    }

    private void backdateRequestBeyondTheGracePeriod(UUID accountId) {
        int updated = jdbc.update("""
                UPDATE auth_data.auth_account
                   SET deletion_requested_at = now() - interval '31 days'
                 WHERE id = ?
                """, accountId);
        assertThat(updated).isEqualTo(1);
    }

    // --- assertions ----------------------------------------------------------------------------

    /**
     * Waits for the reactions to an event to land.
     *
     * <p>{@code @ApplicationModuleListener} is asynchronous, so publishing returns long before the
     * seven modules have finished deleting anything — the work shows up on {@code task-N} threads.
     * Asserting straight after the call passes or fails depending on thread scheduling, which is the
     * worst possible property for a test about data being destroyed.
     */
    private static void eventually(org.awaitility.core.ThrowingRunnable assertion) {
        org.awaitility.Awaitility.await()
                .atMost(java.time.Duration.ofSeconds(20))
                .pollInterval(java.time.Duration.ofMillis(100))
                .untilAsserted(assertion);
    }

    /**
     * Every table docs/21 §21.1 says an erased account must vanish from. Written as a map so a
     * failure names the table that still holds data instead of just reporting a wrong number.
     */
    private Map<String, Integer> rowsAcrossEveryModule(UUID userId) {
        Map<String, Integer> rows = new LinkedHashMap<>();
        rows.put("user_data.user_profile", count("user_data.user_profile", "id", userId));
        rows.put("user_data.user_settings", count("user_data.user_settings", "user_id", userId));
        rows.put("user_data.user_weight_measurement",
                count("user_data.user_weight_measurement", "user_id", userId));
        rows.put("plan_data.training_plan",
                count("plan_data.training_plan", "owner_user_id", userId));
        rows.put("workout_data.workout_session",
                count("workout_data.workout_session", "user_id", userId));
        rows.put("workout_data.personal_record",
                count("workout_data.personal_record", "user_id", userId));
        rows.put("exercise_data.exercise_favorite",
                count("exercise_data.exercise_favorite", "user_id", userId));
        rows.put("exercise_data.exercise_submission",
                count("exercise_data.exercise_submission", "author_user_id", userId));
        rows.put("exercise_data.exercise", count("exercise_data.exercise", "owner_user_id", userId));
        rows.put("media_data.media_file", count("media_data.media_file", "owner_user_id", userId));
        // docs/21 §21.1 gives chat the one qualified answer in the table: the person's messages and
        // attachments go, the conversation keeps a "user deleted" marker so the other side is not
        // left reading a wall of holes. So what must reach zero is live message content, not rows —
        // and conversationSurvivesAsATombstone below pins the other half of that sentence.
        rows.put("chat_data.message (live)", liveMessagesOf(userId));
        return rows;
    }

    /** One conversation and one message from this person, with somebody else on the other side. */
    private void seedConversationWith(UUID userId) {
        UUID conversationId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO chat_data.conversation
                    (id, trainer_user_id, client_user_id, created_at, last_message_at, version)
                VALUES (?, ?, ?, now(), now(), 0)
                """, conversationId, UUID.randomUUID(), userId);
        jdbc.update("""
                INSERT INTO chat_data.message
                    (id, conversation_id, sender_user_id, body, ref_type, is_deleted, created_at)
                VALUES (?, ?, ?, 'See you on Tuesday', 'NONE', FALSE, now())
                """, UUID.randomUUID(), conversationId, userId);
        conversationsOf.put(userId, conversationId);
    }

    private final Map<UUID, UUID> conversationsOf = new LinkedHashMap<>();

    /** Content gone, structure kept. Counting rows here would assert the opposite of docs/21 §21.1. */
    private int liveMessagesOf(UUID userId) {
        Integer count = jdbc.queryForObject(
                "SELECT count(*) FROM chat_data.message "
                        + "WHERE sender_user_id = ? AND is_deleted = FALSE",
                Integer.class, userId);
        return count == null ? 0 : count;
    }

    private int count(String table, String column, UUID value) {
        Integer count = jdbc.queryForObject(
                "SELECT count(*) FROM " + table + " WHERE " + column + " = ?", Integer.class, value);
        return count == null ? 0 : count;
    }

    private boolean exerciseExists(UUID exerciseId) {
        return count("exercise_data.exercise", "id", exerciseId) == 1;
    }

    private String status(UUID accountId) {
        return jdbc.queryForObject(
                "SELECT status FROM auth_data.auth_account WHERE id = ?", String.class, accountId);
    }

    private String relationStatus(UUID relationId) {
        return jdbc.queryForObject(
                "SELECT status FROM coaching_data.coaching_relation WHERE id = ?",
                String.class, relationId);
    }
}
