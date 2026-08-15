package com.fitness.configuration;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Guards the module-aware migration layout. A single Flyway instance scanning
 * {@code classpath:db/migration} would fail at startup because every module folder restarts its
 * version numbering at {@code V1}.
 */
class ModuleMigrationLayoutTest {

    private static final Path MIGRATIONS = Path.of("src", "main", "resources", "db", "migration");
    private static final String ROOT_FOLDER = "__root";

    @Test
    void rootFlywayInstanceIsLimitedToTheRootMigrationFolder() throws IOException {
        String configuration = Files.readString(
                Path.of("src", "main", "resources", "application.yaml"));

        assertThat(configuration).contains("locations: classpath:db/migration/__root");
        assertThat(configuration).doesNotContain("locations: classpath:db/migration\n");
    }

    @Test
    void everyModuleMigrationFolderIsApplied() throws IOException {
        List<String> folders = migrationFolders();

        assertThat(folders).contains(ROOT_FOLDER);
        assertThat(folders.stream().filter(folder -> !folder.equals(ROOT_FOLDER)).toList())
                .containsExactlyInAnyOrderElementsOf(ModuleMigrationCallback.MODULES);
    }

    @Test
    void versionsAreUniqueInsideEveryMigrationFolder() throws IOException {
        for (String folder : migrationFolders()) {
            Set<String> versions = new HashSet<>();
            List<String> duplicates = new ArrayList<>();
            for (String migration : migrationsIn(folder)) {
                String version = migration.substring(1, migration.indexOf("__"));
                if (!versions.add(version)) {
                    duplicates.add(folder + "/" + migration);
                }
            }
            assertThat(duplicates).as("duplicate versions in %s", folder).isEmpty();
            assertThat(versions).as("migrations in %s", folder).isNotEmpty();
        }
    }

    private static List<String> migrationFolders() throws IOException {
        try (Stream<Path> children = Files.list(MIGRATIONS)) {
            return children.filter(Files::isDirectory)
                    .map(path -> path.getFileName().toString())
                    .sorted()
                    .toList();
        }
    }

    private static List<String> migrationsIn(String folder) throws IOException {
        try (Stream<Path> children = Files.list(MIGRATIONS.resolve(folder))) {
            return children.map(path -> path.getFileName().toString())
                    .filter(name -> name.startsWith("V") && name.contains("__") && name.endsWith(".sql"))
                    .sorted()
                    .toList();
        }
    }
}
