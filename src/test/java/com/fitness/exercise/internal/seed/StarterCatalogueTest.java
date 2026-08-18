package com.fitness.exercise.internal.seed;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

import com.fitness.exercise.spi.ExerciseMediaPort;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;
import tools.jackson.databind.json.JsonMapper;

/**
 * docs/30 §30.4 step 2: "the catalogue is seeded" is what done means for the exercise step.
 *
 * <p>It was not. {@code GET /api/v1/exercises} returned nothing on a clean install, because the
 * import needed an 800-exercise dataset fetched from elsewhere. The catalogue screen had nothing to
 * show and the programme builder could not be exercised against real data at all.
 *
 * <p>A starter set now ships in the repository and is the default source of the {@code
 * exercise-seed} profile. These assertions are what "shipping" has to mean: the file is on the
 * classpath, it parses, every label in it maps to a known code, and importing it twice does not
 * duplicate anything.
 */
class StarterCatalogueTest {

    private static final String STARTER = "classpath:exercise-seed/starter-catalogue.json";
    private static final Clock FIXED_CLOCK =
            Clock.fixed(Instant.parse("2026-08-14T12:00:00Z"), ZoneOffset.UTC);

    @Test
    @DisplayName("The starter catalogue ships, parses, and fills the catalogue")
    void theStarterCatalogueImports() {
        InMemoryWriter writer = new InMemoryWriter();

        ExerciseSeedReport report = loader(writer).importCatalogue(starterProperties());

        assertThat(report.rowsRead())
                .as("a starter catalogue with nothing in it would satisfy nobody")
                .isGreaterThanOrEqualTo(30);
        assertThat(report.created()).isEqualTo(report.rowsRead());
        assertThat(writer.rows).hasSize((int) report.rowsRead());
    }

    /**
     * Getting started must be repeatable. Someone who runs the seed command twice — or runs it after
     * pulling — should end up with the same catalogue, not two of it.
     */
    @Test
    @DisplayName("Importing the starter catalogue twice changes nothing the second time")
    void theImportIsIdempotent() {
        InMemoryWriter writer = new InMemoryWriter();
        ExerciseSeedLoader loader = loader(writer);

        ExerciseSeedReport first = loader.importCatalogue(starterProperties());
        ExerciseSeedReport second = loader.importCatalogue(starterProperties());

        assertThat(second.created()).isZero();
        assertThat(second.unchanged()).isEqualTo(first.created());
        assertThat(writer.rows).hasSize((int) first.rowsRead());
    }

    /**
     * Every muscle, equipment and level label in the starter file has to be one the mapping knows.
     * A typo here would import an exercise into the wrong group, or fail on a fresh machine only —
     * which is exactly the class of problem this file exists to remove.
     */
    @Test
    @DisplayName("Every label in the starter catalogue maps to a known code")
    void everyLabelIsMapped() {
        InMemoryWriter writer = new InMemoryWriter();

        loader(writer).importCatalogue(starterProperties());

        assertThat(writer.rows.values()).allSatisfy(command -> {
            assertThat(command.getPrimaryMuscleCode()).isNotBlank();
            assertThat(command.getDifficulty()).isNotNull();
            assertThat(command.getMeasurementType()).isNotNull();
        });
    }

    private static ExerciseSeedProperties starterProperties() {
        return new ExerciseSeedProperties(
                STARTER,
                "",
                "classpath:exercise-seed/free-exercise-db-mapping.properties",
                false,
                16 * 1024 * 1024,
                10 * 1024 * 1024);
    }

    private static ExerciseSeedLoader loader(SeedExerciseWriter writer) {
        return new ExerciseSeedLoader(
                new SeedSourceReader(),
                new SeedDatasetParser(JsonMapper.builder().build()),
                new DefaultResourceLoader(),
                new NoImages(),
                writer,
                FIXED_CLOCK);
    }

    private static final class InMemoryWriter implements SeedExerciseWriter {

        private final Map<String, SeedExerciseCommand> rows = new LinkedHashMap<>();

        @Override
        public SeedWriteResult upsert(SeedExerciseCommand command) {
            boolean existed = rows.containsKey(command.getExternalId());
            rows.put(command.getExternalId(), command);
            UUID id = UUID.nameUUIDFromBytes(command.getExternalId().getBytes(UTF_8));
            return new SeedWriteResult(id,
                    existed ? SeedWriteResult.Outcome.UNCHANGED : SeedWriteResult.Outcome.CREATED);
        }

        @Override
        public long countImported() {
            return rows.size();
        }
    }

    /** The starter set ships without images deliberately; nothing should ask this for one. */
    private static final class NoImages implements ExerciseMediaPort {

        @Override
        public UUID importImage(String externalId, byte[] content, String contentType) {
            throw new AssertionError(
                    "The starter catalogue must not reference images: " + externalId);
        }

        @Override
        public boolean isUsable(UUID mediaId, UUID ownerUserId) {
            return false;
        }
    }
}
