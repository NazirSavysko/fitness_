package com.fitness.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import javax.sql.DataSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * The safety net. It asserts almost nothing, and that is the point.
 *
 * <p>docs/31 decision 60. Five independent faults once stopped this application from starting — two
 * beans that collided on name, a final class that could not be proxied, a missing autoconfiguration
 * module, a migration strategy that overrode the project's own, and an extension in the wrong schema
 * — and several hundred green unit tests said nothing about any of them. Every one would have been
 * caught here in under a minute.
 *
 * <p>Deliberately <strong>not</strong> gated on Docker, unlike the other integration tests in this
 * package. A safety net that quietly skips itself is not a safety net: on a machine without Docker
 * this fails loudly, which is the correct answer to "can this application start?" when the question
 * cannot be answered.
 */
@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
@DisplayName("The application starts")
class ApplicationStartsTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Autowired
    ApplicationContext context;
    @Autowired
    DataSource dataSource;

    @Test
    void theContextComesUp() {
        assertThat(context).isNotNull();
        assertThat(context.getBeanDefinitionCount()).isPositive();
    }

    /**
     * Flyway ran, and it ran the module folders too — not only the shared ones. The module
     * migrations are applied by this project's own callback rather than by Boot, so "Flyway is on the
     * classpath" and "the schema exists" are separate facts and only the second one matters.
     */
    @Test
    void everyModuleMigrationHasBeenApplied() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        for (String table : new String[] {
                "auth_data.auth_account",
                "user_data.user_profile",
                "exercise_data.exercise",
                "plan_data.training_plan",
                "workout_data.workout_session",
                "coaching_data.coaching_relation",
                "platform_data.event_publication"}) {
            assertThat(jdbc.queryForObject("SELECT to_regclass(?) IS NOT NULL", Boolean.class, table))
                    .as("%s exists", table)
                    .isTrue();
        }
    }
}
