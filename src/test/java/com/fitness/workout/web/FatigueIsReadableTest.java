package com.fitness.workout.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.fitness.workout.web.dto.WorkoutResponses;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * docs/08 §8.4 computes fatigue, docs/09 §9.4 step 4 puts it on the screen — per set, per exercise
 * and per session.
 *
 * <p>It was computed and stored from the beginning and none of it reached the API: the columns
 * existed, the numbers were correct, and no response carried them. docs/34's own audit rule calls a
 * field with no way to read it PARTIAL, and this is the test that keeps it read.
 */
class FatigueIsReadableTest {

    @Test
    @DisplayName("A set carries the drop against the best working set of its exercise")
    void aSetReportsItsFatigue() {
        assertThat(componentsOf(WorkoutResponses.SetResponse.class)).contains("fatiguePct");
    }

    @Test
    void anExerciseReportsItsLastAndAverageFatigue() {
        assertThat(componentsOf(WorkoutResponses.ExerciseResponse.class))
                .contains("fatigueLastPct", "fatigueAvgPct");
    }

    @Test
    void aSessionReportsItsFatigueIndex() {
        assertThat(componentsOf(WorkoutResponses.SessionResponse.class)).contains("fatigueIndex");
    }

    /** The totals docs/09 §9.4 reads beside fatigue, so the row is complete rather than half of it. */
    @Test
    void theTonnageAndRepetitionsBesideItAreThereToo() {
        assertThat(componentsOf(WorkoutResponses.SetResponse.class))
                .contains("tonnageKg", "totalReps");
        assertThat(componentsOf(WorkoutResponses.SessionResponse.class))
                .contains("totalTonnageKg", "totalReps", "totalSets", "durationSec");
    }

    private static List<String> componentsOf(Class<?> type) {
        return Arrays.stream(type.getRecordComponents()).map(RecordComponent::getName).toList();
    }
}
