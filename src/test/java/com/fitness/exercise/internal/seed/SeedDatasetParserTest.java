package com.fitness.exercise.internal.seed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitness.exercise.api.MeasurementType;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;
import tools.jackson.databind.json.JsonMapper;

class SeedDatasetParserTest {

    private final SeedDatasetParser parser = new SeedDatasetParser(JsonMapper.builder().build());
    private final SeedMapping mapping = SeedMapping.load(
            new DefaultResourceLoader(), "classpath:exercise-seed/free-exercise-db-mapping.properties");

    @Test
    void parse_mapsReferenceValuesNormalizesNamesAndDerivesMeasurement() {
        String json = """
                [
                  {
                    "id": "push-up",
                    "name": "  Push   Up ",
                    "level": "beginner",
                    "mechanic": "compound",
                    "equipment": "body only",
                    "primaryMuscles": ["chest"],
                    "secondaryMuscles": ["triceps", "chest"],
                    "instructions": ["Brace the trunk.", "Press away from the floor."],
                    "category": "strength",
                    "images": ["push-up/0.jpg"]
                  },
                  {
                    "id": "plank",
                    "name": "Plank",
                    "level": "intermediate",
                    "mechanic": "isolation",
                    "equipment": null,
                    "primaryMuscles": ["abdominals"],
                    "secondaryMuscles": [],
                    "instructions": ["Hold position."],
                    "category": "strength",
                    "images": ["plank/0.jpg"]
                  }
                ]
                """;

        var definitions = parser.parse(json.getBytes(StandardCharsets.UTF_8), mapping);

        assertThat(definitions).hasSize(2);
        SeedExerciseDefinition pushUp = definitions.getFirst();
        assertThat(pushUp.getName()).isEqualTo("Push Up");
        assertThat(pushUp.getPrimaryMuscleCode()).isEqualTo("CHEST");
        assertThat(pushUp.getSecondaryMuscleCodes()).containsExactly("TRICEPS");
        assertThat(pushUp.getEquipmentCodes()).containsExactly("BODYWEIGHT");
        assertThat(pushUp.getMeasurementType()).isEqualTo(MeasurementType.REPS_ONLY);
        assertThat(pushUp.getDescription()).contains("Brace the trunk.", "Press away from the floor.");

        SeedExerciseDefinition plank = definitions.get(1);
        assertThat(plank.getEquipmentCodes()).containsExactly("NONE");
        assertThat(plank.getMeasurementType()).isEqualTo(MeasurementType.TIME);
    }

    @Test
    void parse_reportsEveryUnknownMappingInsteadOfDefaulting() {
        String json = """
                [{
                  "id": "unknown-row",
                  "name": "Unknown exercise",
                  "level": "legendary",
                  "mechanic": "mystery",
                  "equipment": "quantum machine",
                  "primaryMuscles": ["third arm"],
                  "secondaryMuscles": [],
                  "instructions": [],
                  "images": []
                }]
                """;

        assertThatThrownBy(() -> parser.parse(json.getBytes(StandardCharsets.UTF_8), mapping))
                .isInstanceOfSatisfying(ExerciseSeedImportException.class, exception -> {
                    assertThat(exception.problems())
                            .extracting(SeedImportProblem::field)
                            .contains("primaryMuscles", "equipment", "level", "mechanic");
                    assertThat(exception.getMessage()).contains("third arm", "quantum machine", "legendary");
                });
    }

    @Test
    void parse_rejectsNonArrayRootAndUnsafeText() {
        assertThatThrownBy(() -> parser.parse("{}".getBytes(StandardCharsets.UTF_8), mapping))
                .isInstanceOf(ExerciseSeedImportException.class)
                .hasMessageContaining("root must be a JSON array");
        assertThatThrownBy(() -> parser.parse("[]".getBytes(StandardCharsets.UTF_8), mapping))
                .isInstanceOf(ExerciseSeedImportException.class)
                .hasMessageContaining("at least one exercise");

        String unsafe = """
                [{
                  "id":"unsafe", "name":"Unsafe exercise", "level":"beginner",
                  "equipment":"body only", "primaryMuscles":["chest"],
                  "instructions":["<script>alert(1)</script>"], "images":["unsafe/0.jpg"]
                }]
                """;
        assertThatThrownBy(() -> parser.parse(unsafe.getBytes(StandardCharsets.UTF_8), mapping))
                .isInstanceOf(ExerciseSeedImportException.class)
                .hasMessageContaining("HTML tags are not allowed");
    }
}
