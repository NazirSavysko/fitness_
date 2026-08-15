package com.fitness.exercise.internal.seed;

import com.fitness.exercise.spi.ExerciseMediaPort;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
@RequiredArgsConstructor
public class ExerciseSeedLoader {

    private final SeedSourceReader sourceReader;
    private final SeedDatasetParser parser;
    private final ResourceLoader resourceLoader;
    private final ExerciseMediaPort mediaPort;
    private final SeedExerciseWriter writer;
    private final Clock clock;

    @Transactional
    public ExerciseSeedReport importCatalogue(ExerciseSeedProperties properties) {
        requireSource(properties.source());
        Instant startedAt = Instant.now(clock);
        SeedPayload source = sourceReader.read(properties.source(), properties.maxSourceBytes());
        SeedMapping mapping = SeedMapping.load(resourceLoader, properties.mapping());
        List<SeedExerciseDefinition> definitions = parser.parse(source.content(), mapping);
        verifyImageReferences(definitions, properties.failOnMissingImage());

        String imageBase = properties.imageBase().isBlank()
                ? sourceReader.inferImageBase(properties.source())
                : properties.imageBase();
        long created = 0;
        long updated = 0;
        long unchanged = 0;
        long imagesImported = 0;

        for (SeedExerciseDefinition definition : definitions) {
            UUID imageMediaId = importImage(definition, imageBase, properties);
            if (imageMediaId != null) {
                imagesImported++;
            }
            SeedWriteResult result;
            try {
                result = writer.upsert(toCommand(definition, imageMediaId));
            } catch (RuntimeException exception) {
                throw new ExerciseSeedImportException(
                        new SeedImportProblem(definition.getRowNumber(), definition.getExternalId(),
                                "persistence", null, "catalogue row could not be written"), exception);
            }
            switch (result.outcome()) {
                case CREATED -> created++;
                case UPDATED -> updated++;
                case UNCHANGED -> unchanged++;
            }
        }

        ExerciseSeedReport report = new ExerciseSeedReport(
                definitions.size(),
                created,
                updated,
                unchanged,
                imagesImported,
                writer.countImported(),
                Duration.between(startedAt, Instant.now(clock)));
        log.info("Exercise seed import completed: rows={}, created={}, updated={}, unchanged={}, images={}, "
                        + "totalImported={}, durationMs={}",
                report.rowsRead(), report.created(), report.updated(), report.unchanged(), report.imagesImported(),
                report.importedRowCount(), report.duration().toMillis());
        return report;
    }

    private @Nullable UUID importImage(
            SeedExerciseDefinition definition,
            String imageBase,
            ExerciseSeedProperties properties
    ) {
        String imageReference = definition.getImageReference();
        if (imageReference == null) {
            return null;
        }
        try {
            String imageLocation = sourceReader.resolveImage(imageBase, imageReference);
            SeedPayload image = sourceReader.read(imageLocation, properties.maxImageBytes());
            return mediaPort.importImage(
                    "free-exercise-db:" + definition.getExternalId(), image.content(), image.contentType());
        } catch (RuntimeException exception) {
            if (!properties.failOnMissingImage()) {
                log.warn("Skipping unavailable seed image for exercise {}: {}",
                        definition.getExternalId(), exception.getMessage());
                return null;
            }
            throw new ExerciseSeedImportException(
                    new SeedImportProblem(definition.getRowNumber(), definition.getExternalId(),
                            "images", imageReference, "image could not be imported"), exception);
        }
    }

    private static SeedExerciseCommand toCommand(
            SeedExerciseDefinition definition,
            @Nullable UUID imageMediaId
    ) {
        return SeedExerciseCommand.builder()
                .externalId(definition.getExternalId())
                .name(definition.getName())
                .description(definition.getDescription())
                .commonMistakes(definition.getCommonMistakes())
                .primaryMuscleCode(definition.getPrimaryMuscleCode())
                .secondaryMuscleCodes(definition.getSecondaryMuscleCodes())
                .equipmentCodes(definition.getEquipmentCodes())
                .measurementType(definition.getMeasurementType())
                .character(definition.getCharacter())
                .movementType(definition.getMovementType())
                .difficulty(definition.getDifficulty())
                .laterality(definition.getLaterality())
                .imageMediaId(imageMediaId)
                .build();
    }

    private static void requireSource(String source) {
        if (source.isBlank()) {
            throw new IllegalStateException(
                    "exercise-seed requires fitness.exercise.seed.source or FITNESS_EXERCISE_SEED_SOURCE");
        }
    }

    private static void verifyImageReferences(
            List<SeedExerciseDefinition> definitions,
            boolean failOnMissingImage
    ) {
        if (!failOnMissingImage) {
            return;
        }
        List<SeedImportProblem> missing = definitions.stream()
                .filter(definition -> definition.getImageReference() == null)
                .map(definition -> new SeedImportProblem(definition.getRowNumber(), definition.getExternalId(),
                        "images", null, "at least one source image is required"))
                .toList();
        if (!missing.isEmpty()) {
            throw new ExerciseSeedImportException(missing);
        }
    }
}
