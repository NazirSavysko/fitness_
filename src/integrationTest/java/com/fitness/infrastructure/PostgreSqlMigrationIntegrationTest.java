package com.fitness.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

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

        Flyway userFlyway = flyway("flyway_schema_history_user", "classpath:db/migration/user", true);
        MigrateResult userResult = userFlyway.migrate();

        assertThat(rootResult.success).isTrue();
        assertThat(rootResult.migrationsExecuted).isEqualTo(1);
        assertThat(userResult.success).isTrue();
        assertThat(userResult.migrationsExecuted).isEqualTo(2);

        try (Connection connection = connection()) {
            assertThat(schemas(connection)).contains("platform_data", "user_data");
            assertThat(tables(connection, "platform_data"))
                    .contains("event_publication", "flyway_schema_history", "flyway_schema_history_user");
            assertThat(tables(connection, "user_data")).containsExactlyInAnyOrder(
                    "trainer_link",
                    "trainer_profile",
                    "trainer_profile_specialization",
                    "trainer_specialization_catalog",
                    "user_profile",
                    "user_settings",
                    "user_weight_measurement"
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
            assertThat(queryInt(connection,
                    "SELECT count(*) FROM user_data.trainer_specialization_catalog WHERE active"))
                    .isEqualTo(5);
            assertThat(queryInt(connection,
                    "SELECT count(*) FROM platform_data.flyway_schema_history WHERE success"))
                    .isEqualTo(1);
            assertThat(queryInt(connection,
                    "SELECT count(*) FROM platform_data.flyway_schema_history_user WHERE success"))
                    .isEqualTo(3);

            verifyUserAggregateCascade(connection);
        }

        assertThat(rootFlyway.migrate().migrationsExecuted).isZero();
        assertThat(userFlyway.migrate().migrationsExecuted).isZero();
    }

    private static Flyway flyway(String historyTable, String location, boolean baseline) {
        var configuration = Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations(location)
                .defaultSchema("platform_data")
                .schemas("platform_data", "user_data")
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

    private static Set<String> schemas(Connection connection) throws SQLException {
        return queryStrings(connection,
                "SELECT schema_name FROM information_schema.schemata "
                        + "WHERE schema_name IN ('platform_data', 'user_data')");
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
                "INSERT INTO user_data.user_profile (id) VALUES (?)");
             PreparedStatement settings = connection.prepareStatement(
                     "INSERT INTO user_data.user_settings (user_id) VALUES (?)");
             PreparedStatement weight = connection.prepareStatement(
                     "INSERT INTO user_data.user_weight_measurement "
                             + "(id, user_id, weight_kg, measured_at) VALUES (?, ?, 82.500, CURRENT_TIMESTAMP)");
             PreparedStatement trainer = connection.prepareStatement(
                     "INSERT INTO user_data.trainer_profile (user_id, accepting_clients) VALUES (?, FALSE)");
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
