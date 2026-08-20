package com.fitness.configuration;

import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.callback.Callback;
import org.flywaydb.core.api.callback.Context;
import org.flywaydb.core.api.callback.Event;
import org.flywaydb.core.api.configuration.Configuration;
import org.flywaydb.core.api.output.MigrateResult;
import org.springframework.stereotype.Component;

/**
 * Applies the module-owned migrations after the shared {@code __root} migrations.
 *
 * <p>Every module keeps its own migration folder and its own Flyway history table, so version
 * numbers only have to be unique inside a module. A single Flyway instance pointed at
 * {@code classpath:db/migration} would scan all folders at once and reject the duplicated
 * {@code V1}/{@code V2} versions, so the root instance is limited to {@code __root} and the module
 * instances run from here, inside the same migration step that the JPA bootstrap already waits for.
 */
@Slf4j
@Component
public class ModuleMigrationCallback implements Callback {

    /** Module migration folders under {@code classpath:db/migration}, applied in this order. */
    public static final List<String> MODULES =
            List.of(
                    "auth", "media", "user", "exercise", "plan", "workout", "coaching", "chat",
                    "notification", "admin");

    private static final String LOCATION_PREFIX = "classpath:db/migration/";
    private static final String HISTORY_TABLE_PREFIX = "flyway_schema_history_";

    @Override
    public boolean supports(Event event, Context context) {
        return event == Event.AFTER_MIGRATE;
    }

    @Override
    public boolean canHandleInTransaction(Event event, Context context) {
        return false;
    }

    @Override
    public void handle(Event event, Context context) {
        Configuration root = context.getConfiguration();
        for (String module : MODULES) {
            MigrateResult result = Flyway.configure()
                    .dataSource(root.getDataSource())
                    .locations(LOCATION_PREFIX + module)
                    .defaultSchema(root.getDefaultSchema())
                    .schemas(root.getSchemas())
                    .table(HISTORY_TABLE_PREFIX + module)
                    .baselineOnMigrate(true)
                    .baselineVersion("0")
                    .cleanDisabled(true)
                    .load()
                    .migrate();
            log.info("Applied {} migration(s) for module {}", result.migrationsExecuted, module);
        }
    }

    @Override
    public String getCallbackName() {
        return "ModuleMigrations";
    }
}
