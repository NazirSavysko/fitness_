package com.fitness.exercise.internal.seed;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitness.exercise.spi.ExerciseMediaPort;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.DefaultResourceLoader;
import tools.jackson.databind.json.JsonMapper;

class ExerciseSeedLoaderTest {

    /** docs/31 decision 59: no test depends on the real clock. The loader only stamps rows with it. */
    private static final Clock FIXED_CLOCK =
            Clock.fixed(Instant.parse("2026-08-14T12:00:00Z"), ZoneOffset.UTC);

    @TempDir
    Path temporaryDirectory;

    @Test
    void importingTheSameDatasetTwiceKeepsTheSameRowCount() throws Exception {
        Path images = createFixture();
        Path source = temporaryDirectory.resolve("exercises.json");
        Files.writeString(source, fixtureJson());
        InMemoryWriter writer = new InMemoryWriter();
        CountingMediaPort media = new CountingMediaPort();
        ExerciseSeedLoader loader = loader(writer, media);
        ExerciseSeedProperties properties = properties(source, images, true);

        ExerciseSeedReport first = loader.importCatalogue(properties);
        ExerciseSeedReport second = loader.importCatalogue(properties);

        assertThat(first.created()).isEqualTo(2);
        assertThat(first.updated()).isZero();
        assertThat(first.importedRowCount()).isEqualTo(2);
        assertThat(second.created()).isZero();
        assertThat(second.unchanged()).isEqualTo(2);
        assertThat(second.importedRowCount()).isEqualTo(2);
        assertThat(writer.rows).hasSize(2);
        assertThat(media.imports).isEqualTo(4);
        assertThat(media.uniqueMediaIds).hasSize(2);
    }

    @Test
    void blankSourceFailsAtTheExplicitCommandBoundaryWithActionableMessage() {
        ExerciseSeedLoader loader = loader(new InMemoryWriter(), new CountingMediaPort());
        ExerciseSeedProperties properties = new ExerciseSeedProperties(
                "", "", "classpath:exercise-seed/free-exercise-db-mapping.properties",
                true, 1024, 1024);

        assertThatThrownBy(() -> loader.importCatalogue(properties))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("FITNESS_EXERCISE_SEED_SOURCE");
    }

    @Test
    void missingImageFailsBeforeAnyCatalogueRowIsWritten() throws Exception {
        Path source = temporaryDirectory.resolve("exercises.json");
        Files.writeString(source, fixtureJson());
        InMemoryWriter writer = new InMemoryWriter();
        ExerciseSeedLoader loader = loader(writer, new CountingMediaPort());

        assertThatThrownBy(() -> loader.importCatalogue(properties(source, temporaryDirectory, true)))
                .isInstanceOf(ExerciseSeedImportException.class)
                .hasMessageContaining("image could not be imported");
        assertThat(writer.rows).isEmpty();
    }

    private ExerciseSeedLoader loader(SeedExerciseWriter writer, ExerciseMediaPort mediaPort) {
        return new ExerciseSeedLoader(
                new SeedSourceReader(),
                new SeedDatasetParser(JsonMapper.builder().build()),
                new DefaultResourceLoader(),
                mediaPort,
                writer,
                FIXED_CLOCK);
    }

    private ExerciseSeedProperties properties(Path source, Path images, boolean failOnMissingImage) {
        return new ExerciseSeedProperties(
                source.toString(),
                images.toString(),
                "classpath:exercise-seed/free-exercise-db-mapping.properties",
                failOnMissingImage,
                1024 * 1024,
                1024 * 1024);
    }

    private Path createFixture() throws Exception {
        Path images = Files.createDirectories(temporaryDirectory.resolve("images"));
        Path first = Files.createDirectories(images.resolve("push-up")).resolve("0.jpg");
        Path second = Files.createDirectories(images.resolve("plank")).resolve("0.jpg");
        Files.writeString(first, "push-up-image");
        Files.writeString(second, "plank-image");
        return images;
    }

    private static String fixtureJson() {
        return """
                [
                  {
                    "id":"push-up", "name":"Push Up", "level":"beginner", "mechanic":"compound",
                    "equipment":"body only", "primaryMuscles":["chest"],
                    "secondaryMuscles":["triceps"], "instructions":["Press up."],
                    "images":["push-up/0.jpg"]
                  },
                  {
                    "id":"plank", "name":"Plank", "level":"intermediate", "mechanic":"isolation",
                    "equipment":null, "primaryMuscles":["abdominals"],
                    "secondaryMuscles":[], "instructions":["Hold."],
                    "images":["plank/0.jpg"]
                  }
                ]
                """;
    }

    private static final class InMemoryWriter implements SeedExerciseWriter {

        private final Map<String, SeedExerciseCommand> rows = new LinkedHashMap<>();

        @Override
        public SeedWriteResult upsert(SeedExerciseCommand command) {
            SeedExerciseCommand previous = rows.get(command.getExternalId());
            if (previous != null) {
                assertThat(command.getImageMediaId()).isEqualTo(previous.getImageMediaId());
            }
            rows.put(command.getExternalId(), command);
            UUID id = UUID.nameUUIDFromBytes(command.getExternalId().getBytes(UTF_8));
            return new SeedWriteResult(id,
                    previous == null ? SeedWriteResult.Outcome.CREATED : SeedWriteResult.Outcome.UNCHANGED);
        }

        @Override
        public long countImported() {
            return rows.size();
        }
    }

    private static final class CountingMediaPort implements ExerciseMediaPort {

        private int imports;
        private final Set<UUID> uniqueMediaIds = new LinkedHashSet<>();

        @Override
        public UUID importImage(String stableExternalId, byte[] content, String contentType) {
            imports++;
            UUID mediaId = UUID.nameUUIDFromBytes(stableExternalId.getBytes(UTF_8));
            uniqueMediaIds.add(mediaId);
            return mediaId;
        }

        @Override
        public boolean isUsable(UUID mediaId, UUID ownerUserId) {
            return true;
        }
    }
}
