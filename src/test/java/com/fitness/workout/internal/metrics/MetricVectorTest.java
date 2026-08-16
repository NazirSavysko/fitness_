package com.fitness.workout.internal.metrics;

import static org.assertj.core.api.Assertions.assertThat;

import com.fitness.exercise.api.MeasurementType;
import com.fitness.plan.api.SetPurpose;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Runs the calculator against {@code docs/testdata/metric-vectors.json}.
 *
 * <p>The client computes the same numbers locally for immediate display while the server stays
 * authoritative, so the arithmetic exists in two codebases. This file is what stops them drifting:
 * both run against it, and a disagreement changes one file and is noticed on both sides.
 */
class MetricVectorTest {

    private static final Path VECTORS = Path.of("docs", "testdata", "metric-vectors.json");

    @Test
    void theVectorFileIsWhereBothCodebasesExpectIt() {
        assertThat(VECTORS).exists();
    }

    @TestFactory
    Stream<DynamicTest> everyVectorReproducesExactly() throws Exception {
        JsonNode root = JsonMapper.builder().build().readTree(Files.readString(VECTORS));
        List<DynamicTest> tests = new ArrayList<>();
        for (JsonNode vector : root.get("vectors")) {
            tests.add(DynamicTest.dynamicTest(vector.get("name").asString(), () -> check(vector)));
        }
        assertThat(tests).as("the vector file must not be empty").isNotEmpty();
        return tests.stream();
    }

    private static void check(JsonNode vector) {
        MeasurementType measurementType =
                MeasurementType.valueOf(vector.get("measurementType").asString());
        List<MetricInputs.Set> sets = new ArrayList<>();
        for (JsonNode set : vector.get("sets")) {
            List<MetricInputs.Step> steps = new ArrayList<>();
            for (JsonNode step : set.get("steps")) {
                steps.add(new MetricInputs.Step(
                        decimal(step, "weightKg"),
                        integer(step, "reps"),
                        integer(step, "durationSec"),
                        decimal(step, "distanceM")));
            }
            sets.add(new MetricInputs.Set(
                    SetPurpose.valueOf(set.get("purpose").asString()), steps));
        }

        ExerciseMetrics actual = MetricCalculator.forExercise(measurementType, sets);
        JsonNode expected = vector.get("expected");

        assertSame("tonnageKg", decimal(expected, "tonnageKg"), actual.tonnageKg());
        assertThat(actual.reps()).as("reps").isEqualTo(integer(expected, "reps"));
        assertThat(actual.workingSets()).as("workingSets")
                .isEqualTo(expected.get("workingSets").asInt());
        assertSame("fatigueLastPct", decimal(expected, "fatigueLastPct"), actual.fatigueLastPct());
        assertSame("fatigueAvgPct", decimal(expected, "fatigueAvgPct"), actual.fatigueAvgPct());

        JsonNode expectedSets = expected.get("sets");
        assertThat(actual.sets()).as("set count").hasSize(expectedSets.size());
        for (int index = 0; index < expectedSets.size(); index++) {
            JsonNode expectedSet = expectedSets.get(index);
            SetMetrics actualSet = actual.sets().get(index);
            String where = "set " + (index + 1) + " ";
            assertSame(where + "tonnageKg", decimal(expectedSet, "tonnageKg"), actualSet.tonnageKg());
            assertThat(actualSet.totalReps()).as(where + "totalReps")
                    .isEqualTo(integer(expectedSet, "totalReps"));
            assertSame(where + "estimatedStrength",
                    decimal(expectedSet, "estimatedStrength"), actualSet.estimatedStrength());
            assertSame(where + "fatiguePct", decimal(expectedSet, "fatiguePct"), actualSet.fatiguePct());
        }
    }

    /** Compared by value, not by scale: "20" and "20.00" are the same number. */
    private static void assertSame(String field, @Nullable BigDecimal expected, @Nullable BigDecimal actual) {
        if (expected == null) {
            assertThat(actual).as("%s must be null, never zero", field).isNull();
            return;
        }
        assertThat(actual).as(field).isNotNull();
        assertThat(actual).as(field).isEqualByComparingTo(expected);
    }

    private static @Nullable BigDecimal decimal(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : new BigDecimal(value.asString());
    }

    private static @Nullable Integer integer(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asInt();
    }
}
