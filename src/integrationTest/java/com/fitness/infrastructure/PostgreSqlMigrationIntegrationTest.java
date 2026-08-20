package com.fitness.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Set;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.flywaydb.core.api.output.MigrateResult;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers(disabledWithoutDocker = true)
class PostgreSqlMigrationIntegrationTest {

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17.10-alpine")
            .withDatabaseName("fitness")
            .withUsername("fitness")
            .withPassword("fitness-test-password");

    @Test
    void migrate_emptyPostgreSql_moduleMigrationsApplyIdempotently() throws Exception {
        Flyway rootFlyway = flyway("flyway_schema_history", "classpath:db/migration/__root", false);
        MigrateResult rootResult = rootFlyway.migrate();

        Flyway authFlyway = flyway("flyway_schema_history_auth", "classpath:db/migration/auth", true);
        MigrateResult authResult = authFlyway.migrate();

        Flyway userFlyway = flyway("flyway_schema_history_user", "classpath:db/migration/user", true);
        MigrateResult userResult = userFlyway.migrate();

        Flyway exerciseFlyway = flyway(
                "flyway_schema_history_exercise", "classpath:db/migration/exercise", true);
        MigrateResult exerciseResult = exerciseFlyway.migrate();

        Flyway planFlyway = flyway("flyway_schema_history_plan", "classpath:db/migration/plan", true);
        MigrateResult planResult = planFlyway.migrate();

        Flyway workoutFlyway = flyway(
                "flyway_schema_history_workout", "classpath:db/migration/workout", true);
        MigrateResult workoutResult = workoutFlyway.migrate();

        assertThat(rootResult.success).isTrue();
        // One per module schema, plus V7 relocating citext, V8 adding media_data, V9 chat_data,
        // V10 notification_data and V11 admin_data.
        assertThat(rootResult.migrationsExecuted).isEqualTo(11);
        assertThat(workoutResult.success).isTrue();
        assertThat(workoutResult.migrationsExecuted).isEqualTo(2);
        assertThat(authResult.success).isTrue();
        assertThat(authResult.migrationsExecuted).isEqualTo(2);
        assertThat(userResult.success).isTrue();
        assertThat(userResult.migrationsExecuted).isEqualTo(3);
        assertThat(exerciseResult.success).isTrue();
        assertThat(exerciseResult.migrationsExecuted).isEqualTo(4);
        assertThat(planResult.success).isTrue();
        assertThat(planResult.migrationsExecuted).isEqualTo(2);

        try (Connection connection = connection()) {
            assertThat(schemas(connection)).contains(
                    "platform_data", "auth_data", "user_data", "exercise_data", "plan_data",
                    "workout_data");
            assertThat(tables(connection, "platform_data"))
                    .contains(
                            "event_publication",
                            "flyway_schema_history",
                            "flyway_schema_history_auth",
                            "flyway_schema_history_user",
                            "flyway_schema_history_exercise",
                            "flyway_schema_history_plan",
                            "flyway_schema_history_workout");
            assertThat(tables(connection, "auth_data")).containsExactlyInAnyOrder(
                    "auth_account",
                    "auth_account_role",
                    "auth_session",
                    "auth_refresh_token",
                    "auth_one_time_token"
            );
            assertThat(indexes(connection, "auth_data")).contains(
                    "auth_account_email_uk",
                    "auth_session_active_account_idx",
                    "auth_refresh_token_hash_idx",
                    "auth_one_time_token_hash_idx"
            );
            assertThat(queryInt(connection,
                    "SELECT count(*) FROM pg_catalog.pg_extension WHERE extname = 'citext'"))
                    .isEqualTo(1);
            assertThat(tables(connection, "user_data")).containsExactlyInAnyOrder(
                    "trainer_link",
                    "trainer_profile",
                    "trainer_profile_specialization",
                    "trainer_specialization_catalog",
                    "user_profile",
                    "user_settings",
                    "user_weight_measurement"
            );
            assertThat(tables(connection, "exercise_data")).containsExactlyInAnyOrder(
                    "equipment",
                    "exercise",
                    "exercise_alternative",
                    "exercise_equipment",
                    "exercise_favorite",
                    "exercise_secondary_muscle",
                    "exercise_submission",
                    "exercise_translation",
                    "exercise_video_link",
                    "muscle_group"
            );
            assertThat(columns(connection, "platform_data", "event_publication")).contains(
                    "id",
                    "listener_id",
                    "event_type",
                    "serialized_event",
                    "publication_date",
                    "completion_date",
                    "status",
                    "completion_attempts",
                    "last_resubmission_date"
            );
            assertThat(indexes(connection, "platform_data")).contains(
                    "event_publication_serialized_event_hash_idx",
                    "event_publication_by_completion_date_idx"
            );
            assertThat(indexes(connection, "user_data")).contains(
                    "user_weight_measurement_history_idx",
                    "trainer_profile_accepting_clients_idx",
                    "trainer_specialization_catalog_active_order_idx",
                    "trainer_profile_specialization_catalog_idx",
                    "trainer_link_trainer_order_idx"
            );
            assertThat(indexes(connection, "exercise_data")).contains(
                    "muscle_group_active_order_idx",
                    "equipment_active_order_idx",
                    "exercise_visible_owner_idx",
                    "exercise_primary_muscle_idx",
                    "exercise_name_trgm_idx",
                    "exercise_secondary_muscle_group_idx",
                    "exercise_equipment_equipment_idx",
                    "exercise_alternative_target_idx",
                    "exercise_favorite_exercise_idx",
                    "exercise_submission_one_pending_idx",
                    "exercise_submission_admin_queue_idx",
                    "exercise_submission_author_history_idx",
                    "exercise_translation_name_trgm_idx"
            );
            assertThat(queryInt(connection,
                    "SELECT count(*) FROM user_data.trainer_specialization_catalog WHERE active"))
                    .isEqualTo(5);
            // Versions rather than row counts: a history table also holds a baseline row and, for
            // the root instance, a schema-creation row, neither of which is a migration.
            assertThat(appliedVersions(connection, "flyway_schema_history"))
                    .containsExactlyInAnyOrder(
                            "1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11");
            assertThat(appliedVersions(connection, "flyway_schema_history_workout"))
                    .containsExactlyInAnyOrder("0", "1", "2");
            assertThat(appliedVersions(connection, "flyway_schema_history_auth"))
                    .containsExactlyInAnyOrder("0", "1", "2");
            assertThat(appliedVersions(connection, "flyway_schema_history_user"))
                    .containsExactlyInAnyOrder("0", "1", "2", "3");
            assertThat(appliedVersions(connection, "flyway_schema_history_exercise"))
                    .containsExactlyInAnyOrder("0", "1", "2", "3", "4");
            assertThat(appliedVersions(connection, "flyway_schema_history_plan"))
                    .containsExactlyInAnyOrder("0", "1", "2");
            assertThat(queryInt(connection,
                    "SELECT count(*) FROM exercise_data.muscle_group WHERE active"))
                    .isEqualTo(10);
            assertThat(queryInt(connection,
                    "SELECT count(*) FROM exercise_data.equipment WHERE active"))
                    .isEqualTo(12);
            assertThat(queryInt(connection,
                    "SELECT count(*) FROM pg_catalog.pg_extension WHERE extname = 'pg_trgm'"))
                    .isEqualTo(1);

            assertThat(tables(connection, "plan_data")).containsExactlyInAnyOrder(
                    "training_plan",
                    "plan_day",
                    "plan_block",
                    "plan_block_exercise",
                    "plan_exercise_alternative",
                    "plan_set",
                    "plan_set_step"
            );
            assertThat(indexes(connection, "plan_data")).contains(
                    "training_plan_one_active_idx",
                    "training_plan_owner_idx",
                    "training_plan_author_template_idx",
                    "plan_day_plan_idx",
                    "plan_block_day_idx",
                    "plan_block_exercise_block_idx",
                    "plan_block_exercise_catalogue_idx",
                    "plan_exercise_alternative_catalogue_idx",
                    "plan_set_exercise_idx",
                    "plan_set_step_set_idx"
            );

            assertThat(tables(connection, "workout_data")).containsExactlyInAnyOrder(
                    "workout_session",
                    "workout_block",
                    "workout_exercise",
                    "workout_set",
                    "workout_set_step",
                    "workout_video",
                    "personal_record"
            );
            // docs/23 §23.10: every index it lists must exist.
            assertThat(indexes(connection, "workout_data")).contains(
                    "workout_session_history_idx",
                    "workout_session_in_progress_idx",
                    "workout_session_date_idx",
                    "workout_exercise_progress_idx",
                    "workout_set_order_idx",
                    "workout_set_step_set_idx",
                    "workout_video_set_idx",
                    "personal_record_unique_idx"
            );

            verifyUserAggregateCascade(connection);
            verifyExerciseConstraints(connection);
            verifyPlanConstraints(connection);
            verifyWorkoutConstraints(connection);
        }

        assertThat(rootFlyway.migrate().migrationsExecuted).isZero();
        assertThat(authFlyway.migrate().migrationsExecuted).isZero();
        assertThat(userFlyway.migrate().migrationsExecuted).isZero();
        assertThat(exerciseFlyway.migrate().migrationsExecuted).isZero();
        assertThat(planFlyway.migrate().migrationsExecuted).isZero();
        assertThat(workoutFlyway.migrate().migrationsExecuted).isZero();
    }

    /**
     * The session tree cascades from the session, only one session may be running per person, and
     * a finished session always carries an end time (docs/07 §7.2, docs/14 §14.4).
     */
    private static void verifyWorkoutConstraints(Connection connection) throws SQLException {
        UUID sessionId = UUID.fromString("80000000-0000-4000-8000-000000000001");
        UUID blockId = UUID.fromString("80000000-0000-4000-8000-000000000002");
        UUID exerciseRowId = UUID.fromString("80000000-0000-4000-8000-000000000003");
        UUID setId = UUID.fromString("80000000-0000-4000-8000-000000000004");
        UUID stepId = UUID.fromString("80000000-0000-4000-8000-000000000005");
        UUID userId = UUID.fromString("eeeeeeee-2222-4222-8222-222222222222");
        UUID catalogueId = UUID.fromString("dddddddd-dddd-7ddd-8ddd-dddddddddddd");

        execute(connection, "INSERT INTO workout_data.workout_session "
                + "(id, user_id, day_name, status, started_at, user_timezone, workout_date, "
                + "created_at, updated_at) VALUES ('"
                + sessionId + "', '" + userId + "', 'Day A', 'IN_PROGRESS', CURRENT_TIMESTAMP, "
                + "'Europe/Kyiv', CURRENT_DATE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)");
        execute(connection, "INSERT INTO workout_data.workout_block "
                + "(id, session_id, type, order_index, planned_rounds, rest_after_round_sec) VALUES ('"
                + blockId + "', '" + sessionId + "', 'SINGLE', 0, 3, 120)");
        execute(connection, "INSERT INTO workout_data.workout_exercise "
                + "(id, workout_block_id, exercise_id, exercise_name, measurement_type, order_index) "
                + "VALUES ('" + exerciseRowId + "', '" + blockId + "', '" + catalogueId
                + "', 'Bench press', 'WEIGHT_REPS', 0)");
        execute(connection, "INSERT INTO workout_data.workout_set "
                + "(id, workout_exercise_id, set_number, round_number, purpose, technique) VALUES ('"
                + setId + "', '" + exerciseRowId + "', 1, 1, 'WORKING', 'NORMAL')");
        execute(connection, "INSERT INTO workout_data.workout_set_step "
                + "(id, workout_set_id, step_number, weight_kg, reps) VALUES ('"
                + stepId + "', '" + setId + "', 1, 80.00, 10)");

        // Only one session may be running for one person.
        assertThatThrownBy(() -> execute(connection, "INSERT INTO workout_data.workout_session "
                + "(id, user_id, day_name, status, started_at, user_timezone, workout_date, "
                + "created_at, updated_at) VALUES ('"
                + UUID.randomUUID() + "', '" + userId + "', 'Day B', 'IN_PROGRESS', CURRENT_TIMESTAMP, "
                + "'Europe/Kyiv', CURRENT_DATE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)"))
                .isInstanceOf(SQLException.class);
        // A session that is over always carries an end time.
        assertThatThrownBy(() -> execute(connection, "INSERT INTO workout_data.workout_session "
                + "(id, user_id, day_name, status, started_at, user_timezone, workout_date, "
                + "created_at, updated_at) VALUES ('"
                + UUID.randomUUID() + "', '" + UUID.randomUUID() + "', 'Day C', 'COMPLETED', "
                + "CURRENT_TIMESTAMP, 'Europe/Kyiv', CURRENT_DATE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)"))
                .isInstanceOf(SQLException.class);
        // docs/06 §6.8: at most five steps in one set.
        assertThatThrownBy(() -> execute(connection, "INSERT INTO workout_data.workout_set_step "
                + "(id, workout_set_id, step_number, weight_kg, reps) VALUES ('"
                + UUID.randomUUID() + "', '" + setId + "', 6, 60.00, 5)"))
                .isInstanceOf(SQLException.class);

        try (PreparedStatement delete = connection.prepareStatement(
                "DELETE FROM workout_data.workout_session WHERE id = ?")) {
            delete.setObject(1, sessionId);
            assertThat(delete.executeUpdate()).isEqualTo(1);
        }
        assertThat(queryInt(connection, "SELECT count(*) FROM workout_data.workout_block")).isZero();
        assertThat(queryInt(connection, "SELECT count(*) FROM workout_data.workout_exercise")).isZero();
        assertThat(queryInt(connection, "SELECT count(*) FROM workout_data.workout_set")).isZero();
        assertThat(queryInt(connection, "SELECT count(*) FROM workout_data.workout_set_step")).isZero();
    }

    /**
     * The block level exists for every exercise, the tree cascades from the programme, and the
     * same exercise cannot appear twice inside one block (docs/05 §5.5, docs/06 §6.2).
     */
    private static void verifyPlanConstraints(Connection connection) throws SQLException {
        UUID planId = UUID.fromString("70000000-0000-4000-8000-000000000001");
        UUID dayId = UUID.fromString("70000000-0000-4000-8000-000000000002");
        UUID blockId = UUID.fromString("70000000-0000-4000-8000-000000000003");
        UUID blockExerciseId = UUID.fromString("70000000-0000-4000-8000-000000000004");
        UUID setId = UUID.fromString("70000000-0000-4000-8000-000000000005");
        UUID stepId = UUID.fromString("70000000-0000-4000-8000-000000000006");
        UUID exerciseId = UUID.fromString("dddddddd-dddd-7ddd-8ddd-dddddddddddd");
        UUID ownerId = UUID.fromString("eeeeeeee-1111-4111-8111-111111111111");

        execute(connection, "INSERT INTO plan_data.training_plan "
                + "(id, owner_user_id, author_user_id, name, kind, status, created_at, updated_at) VALUES ('"
                + planId + "', '" + ownerId + "', '" + ownerId + "', 'Migration fixture', 'PERSONAL', 'DRAFT', "
                + "CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)");
        execute(connection, "INSERT INTO plan_data.plan_day (id, plan_id, name, order_index) VALUES ('"
                + dayId + "', '" + planId + "', 'Day A', 0)");
        execute(connection, "INSERT INTO plan_data.plan_block "
                + "(id, plan_day_id, type, order_index, rounds, rest_after_round_sec) VALUES ('"
                + blockId + "', '" + dayId + "', 'SINGLE', 0, 3, 120)");
        execute(connection, "INSERT INTO plan_data.plan_block_exercise "
                + "(id, plan_block_id, exercise_id, order_index, target_reps_min, target_reps_max) VALUES ('"
                + blockExerciseId + "', '" + blockId + "', '" + exerciseId + "', 0, 8, 10)");
        execute(connection, "INSERT INTO plan_data.plan_set "
                + "(id, plan_block_exercise_id, order_index, purpose, technique) VALUES ('"
                + setId + "', '" + blockExerciseId + "', 0, 'WORKING', 'NORMAL')");
        execute(connection, "INSERT INTO plan_data.plan_set_step "
                + "(id, plan_set_id, order_index, weight_kg, reps) VALUES ('"
                + stepId + "', '" + setId + "', 0, 80.00, 10)");

        assertThatThrownBy(() -> execute(connection, "INSERT INTO plan_data.plan_block_exercise "
                + "(id, plan_block_id, exercise_id, order_index, target_reps_min, target_reps_max) VALUES ('"
                + UUID.randomUUID() + "', '" + blockId + "', '" + exerciseId + "', 1, 8, 10)"))
                .isInstanceOf(SQLException.class);
        assertThatThrownBy(() -> execute(connection, "INSERT INTO plan_data.plan_block "
                + "(id, plan_day_id, type, order_index, rounds, rest_after_round_sec, rest_inside_round_sec) "
                + "VALUES ('" + UUID.randomUUID() + "', '" + dayId + "', 'SUPERSET', 1, 3, 120, 15)"))
                .isInstanceOf(SQLException.class);
        assertThatThrownBy(() -> execute(connection, "INSERT INTO plan_data.plan_block "
                + "(id, plan_day_id, type, order_index, rounds, rest_after_round_sec) "
                + "VALUES ('" + UUID.randomUUID() + "', '" + dayId + "', 'SINGLE', 2, 21, 120)"))
                .isInstanceOf(SQLException.class);

        try (PreparedStatement delete = connection.prepareStatement(
                "DELETE FROM plan_data.training_plan WHERE id = ?")) {
            delete.setObject(1, planId);
            assertThat(delete.executeUpdate()).isEqualTo(1);
        }
        assertThat(queryInt(connection, "SELECT count(*) FROM plan_data.plan_day")).isZero();
        assertThat(queryInt(connection, "SELECT count(*) FROM plan_data.plan_block")).isZero();
        assertThat(queryInt(connection, "SELECT count(*) FROM plan_data.plan_block_exercise")).isZero();
        assertThat(queryInt(connection, "SELECT count(*) FROM plan_data.plan_set")).isZero();
        assertThat(queryInt(connection, "SELECT count(*) FROM plan_data.plan_set_step")).isZero();
    }

    private static Set<String> appliedVersions(Connection connection, String historyTable) throws SQLException {
        return queryStrings(connection,
                "SELECT version FROM platform_data." + historyTable
                        + " WHERE success AND version IS NOT NULL");
    }

    private static Flyway flyway(String historyTable, String location, boolean baseline) {
        var configuration = Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations(location)
                .defaultSchema("platform_data")
                .schemas("platform_data", "user_data", "exercise_data", "plan_data", "workout_data")
                .table(historyTable)
                .cleanDisabled(true);
        if (baseline) {
            configuration
                    .baselineOnMigrate(true)
                    .baselineVersion(MigrationVersion.fromVersion("0"));
        }
        return configuration.load();
    }

    private static Connection connection() throws SQLException {
        return java.sql.DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    /**
     * Every module schema. The list used to stop at five while the assertion above asked for
     * {@code auth_data}, so the query could not have returned what the test demanded — it had been
     * self-contradictory since the auth module landed, and the suite was never green enough to say so.
     */
    private static Set<String> schemas(Connection connection) throws SQLException {
        return queryStrings(connection,
                "SELECT schema_name FROM information_schema.schemata "
                        + "WHERE schema_name IN "
                        + "('platform_data', 'auth_data', 'media_data', 'user_data', 'exercise_data', "
                        + "'plan_data', 'workout_data', 'coaching_data')");
    }

    private static Set<String> tables(Connection connection, String schema) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = ?")) {
            statement.setString(1, schema);
            return strings(statement);
        }
    }

    private static Set<String> columns(Connection connection, String schema, String table) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT column_name FROM information_schema.columns "
                        + "WHERE table_schema = ? AND table_name = ?")) {
            statement.setString(1, schema);
            statement.setString(2, table);
            return strings(statement);
        }
    }

    private static Set<String> indexes(Connection connection, String schema) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT indexname FROM pg_catalog.pg_indexes WHERE schemaname = ?")) {
            statement.setString(1, schema);
            return strings(statement);
        }
    }

    private static void verifyUserAggregateCascade(Connection connection) throws SQLException {
        UUID userId = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
        UUID measurementId = UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");
        UUID linkId = UUID.fromString("cccccccc-cccc-4ccc-8ccc-cccccccccccc");
        UUID specializationId = UUID.fromString("10000000-0000-4000-8000-000000000001");

        try (PreparedStatement profile = connection.prepareStatement(
                "INSERT INTO user_data.user_profile (id, created_at, updated_at) "
                        + "VALUES (?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)");
             PreparedStatement settings = connection.prepareStatement(
                     "INSERT INTO user_data.user_settings (user_id, updated_at) "
                             + "VALUES (?, CURRENT_TIMESTAMP)");
             PreparedStatement weight = connection.prepareStatement(
                     "INSERT INTO user_data.user_weight_measurement "
                             + "(id, user_id, weight_kg, measured_at, created_at) "
                             + "VALUES (?, ?, 82.500, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)");
             PreparedStatement trainer = connection.prepareStatement(
                     "INSERT INTO user_data.trainer_profile (user_id, accepting_clients, created_at, updated_at) "
                             + "VALUES (?, FALSE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)");
             PreparedStatement specialization = connection.prepareStatement(
                     "INSERT INTO user_data.trainer_profile_specialization "
                             + "(trainer_user_id, specialization_id) VALUES (?, ?)");
             PreparedStatement link = connection.prepareStatement(
                     "INSERT INTO user_data.trainer_link "
                             + "(id, trainer_user_id, url, sort_order) VALUES (?, ?, 'https://example.test', 0)")) {
            profile.setObject(1, userId);
            profile.executeUpdate();
            settings.setObject(1, userId);
            settings.executeUpdate();
            weight.setObject(1, measurementId);
            weight.setObject(2, userId);
            weight.executeUpdate();
            trainer.setObject(1, userId);
            trainer.executeUpdate();
            specialization.setObject(1, userId);
            specialization.setObject(2, specializationId);
            specialization.executeUpdate();
            link.setObject(1, linkId);
            link.setObject(2, userId);
            link.executeUpdate();
        }

        try (PreparedStatement delete = connection.prepareStatement(
                "DELETE FROM user_data.user_profile WHERE id = ?")) {
            delete.setObject(1, userId);
            assertThat(delete.executeUpdate()).isEqualTo(1);
        }

        assertThat(queryInt(connection,
                "SELECT count(*) FROM user_data.user_settings WHERE user_id = '" + userId + "'"))
                .isZero();
        assertThat(queryInt(connection,
                "SELECT count(*) FROM user_data.user_weight_measurement WHERE user_id = '" + userId + "'"))
                .isZero();
        assertThat(queryInt(connection,
                "SELECT count(*) FROM user_data.trainer_profile WHERE user_id = '" + userId + "'"))
                .isZero();
        assertThat(queryInt(connection,
                "SELECT count(*) FROM user_data.trainer_link WHERE trainer_user_id = '" + userId + "'"))
                .isZero();
        assertThat(queryInt(connection,
                "SELECT count(*) FROM user_data.trainer_profile_specialization "
                        + "WHERE trainer_user_id = '" + userId + "'"))
                .isZero();
        assertThat(queryInt(connection,
                "SELECT count(*) FROM user_data.trainer_specialization_catalog"))
                .isEqualTo(5);
    }

    private static void verifyExerciseConstraints(Connection connection) throws SQLException {
        UUID exerciseId = UUID.fromString("dddddddd-dddd-7ddd-8ddd-dddddddddddd");
        UUID muscleId = UUID.fromString("10000000-0000-7000-8000-000000000001");
        UUID equipmentId = UUID.fromString("20000000-0000-7000-8000-000000000005");

        try (PreparedStatement exercise = connection.prepareStatement(
                "INSERT INTO exercise_data.exercise "
                        + "(id, external_id, name, primary_muscle_id, measurement_type, is_custom, owner_user_id, "
                        + "created_at, updated_at) "
                        + "VALUES (?, 'migration-fixture', 'Migration fixture', ?, 'REPS_ONLY', FALSE, NULL, "
                        + "CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)");
             PreparedStatement equipment = connection.prepareStatement(
                     "INSERT INTO exercise_data.exercise_equipment (exercise_id, equipment_id) VALUES (?, ?)")) {
            exercise.setObject(1, exerciseId);
            exercise.setObject(2, muscleId);
            exercise.executeUpdate();
            equipment.setObject(1, exerciseId);
            equipment.setObject(2, equipmentId);
            equipment.executeUpdate();
        }

        assertThatThrownBy(() -> execute(connection,
                "INSERT INTO exercise_data.exercise "
                        + "(id, name, primary_muscle_id, measurement_type, is_custom, owner_user_id) VALUES "
                        + "('eeeeeeee-eeee-7eee-8eee-eeeeeeeeeeee', 'Invalid owner', '" + muscleId
                        + "', 'REPS_ONLY', FALSE, 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa')"))
                .isInstanceOf(SQLException.class);
        assertThatThrownBy(() -> execute(connection,
                "INSERT INTO exercise_data.exercise_alternative "
                        + "(exercise_id, alternative_exercise_id, order_index) VALUES ('" + exerciseId + "', '"
                        + exerciseId + "', 0)"))
                .isInstanceOf(SQLException.class);
        assertThatThrownBy(() -> execute(connection,
                "INSERT INTO exercise_data.exercise_video_link "
                        + "(id, exercise_id, original_url, provider, video_key, start_seconds, order_index) VALUES "
                        + "('ffffffff-ffff-7fff-8fff-ffffffffffff', '" + exerciseId
                        + "', 'https://youtu.be/example', 'YOUTUBE', 'example', -1, 0)"))
                .isInstanceOf(SQLException.class);
    }

    private static void execute(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate(sql);
        }
    }

    private static Set<String> queryStrings(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement(); ResultSet result = statement.executeQuery(sql)) {
            return resultSetStrings(result);
        }
    }

    private static Set<String> strings(PreparedStatement statement) throws SQLException {
        try (ResultSet result = statement.executeQuery()) {
            return resultSetStrings(result);
        }
    }

    private static Set<String> resultSetStrings(ResultSet result) throws SQLException {
        Set<String> values = new java.util.LinkedHashSet<>();
        while (result.next()) {
            values.add(result.getString(1));
        }
        return Set.copyOf(values);
    }

    private static int queryInt(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement(); ResultSet result = statement.executeQuery(sql)) {
            assertThat(result.next()).isTrue();
            return result.getInt(1);
        }
    }
}
