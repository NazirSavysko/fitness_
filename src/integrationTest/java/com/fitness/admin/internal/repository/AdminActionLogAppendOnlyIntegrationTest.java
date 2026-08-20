package com.fitness.admin.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * docs/13 §13.3, docs/53 §10 tests 16 and 18: <strong>the log cannot be modified, and it outlives
 * the account it refers to.</strong>
 *
 * <p>Asserted against a real PostgreSQL, because that is where the guarantee lives. The application
 * connects as the owner of its own schema, so a {@code REVOKE} alone would not stop it — the trigger
 * is what actually holds, and a test that only checked the missing grant would pass while the log
 * stayed editable.
 */
@Testcontainers(disabledWithoutDocker = true)
class AdminActionLogAppendOnlyIntegrationTest {

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17.10-alpine")
            .withDatabaseName("fitness")
            .withUsername("fitness")
            .withPassword("fitness-test-password");

    private static final UUID ENTRY = UUID.fromString("90000000-0000-4000-8000-000000000001");
    private static final UUID ADMIN = UUID.fromString("90000000-0000-4000-8000-000000000002");
    private static final UUID SUBJECT = UUID.fromString("90000000-0000-4000-8000-000000000003");

    @BeforeAll
    static void migrate() {
        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration/__root")
                .defaultSchema("platform_data")
                .schemas("platform_data", "admin_data")
                .createSchemas(true)
                .load()
                .migrate();
        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration/admin")
                .defaultSchema("platform_data")
                .schemas("platform_data", "admin_data")
                .table("flyway_schema_history_admin")
                .baselineOnMigrate(true)
                .baselineVersion("0")
                .load()
                .migrate();
    }

    @Test
    @DisplayName("An entry can be written, and then never changed or removed")
    void theLogIsAppendOnly() throws Exception {
        try (Connection connection = connection()) {
            execute(connection, """
                    INSERT INTO admin_data.admin_action_log
                        (id, admin_user_id, action, target_type, target_id, reason, ip_address, created_at)
                    VALUES ('%s', '%s', 'BLOCK_ACCOUNT', 'ACCOUNT', '%s', 'spam', '10.0.0.1',
                            CURRENT_TIMESTAMP)
                    """.formatted(ENTRY, ADMIN, SUBJECT));

            assertThatThrownBy(() -> execute(connection,
                    "UPDATE admin_data.admin_action_log SET reason = 'nicer' WHERE id = '" + ENTRY + "'"))
                    .isInstanceOf(SQLException.class)
                    .hasMessageContaining("append-only");

            assertThatThrownBy(() -> execute(connection,
                    "DELETE FROM admin_data.admin_action_log WHERE id = '" + ENTRY + "'"))
                    .isInstanceOf(SQLException.class)
                    .hasMessageContaining("append-only");

            assertThatThrownBy(() -> execute(connection,
                    "TRUNCATE admin_data.admin_action_log"))
                    .isInstanceOf(SQLException.class)
                    .hasMessageContaining("append-only");

            // docs/21 §21.1: the entry survives, and what it refers to is an identifier that now
            // resolves to nobody — the anonymised reference the document asks to keep.
            assertThat(count(connection, "SELECT count(*) FROM admin_data.admin_action_log"))
                    .isEqualTo(1);
            assertThat(count(connection,
                    "SELECT count(*) FROM admin_data.admin_action_log WHERE reason = 'spam'"))
                    .isEqualTo(1);
        }
    }

    /** docs/13 §13.4: a blank reason would satisfy "mandatory" while saying nothing. */
    @Test
    void aBlankReasonIsRejectedByTheDatabaseToo() throws Exception {
        try (Connection connection = connection()) {
            assertThatThrownBy(() -> execute(connection, """
                    INSERT INTO admin_data.admin_action_log
                        (id, admin_user_id, action, target_type, reason, created_at)
                    VALUES ('%s', '%s', 'BLOCK_ACCOUNT', 'ACCOUNT', '   ', CURRENT_TIMESTAMP)
                    """.formatted(UUID.randomUUID(), ADMIN)))
                    .isInstanceOf(SQLException.class);
        }
    }

    private static Connection connection() throws SQLException {
        return DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    private static void execute(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private static int count(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(sql)) {
            result.next();
            return result.getInt(1);
        }
    }
}
