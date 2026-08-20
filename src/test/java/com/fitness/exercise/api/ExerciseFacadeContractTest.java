package com.fitness.exercise.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class ExerciseFacadeContractTest {

    /**
     * Three methods to read the catalogue, and two to count it.
     *
     * <p>The counts arrived with docs/13 §13.1: the metrics page needs to know how big the common
     * catalogue is and how many proposals are waiting, and docs/53 §8 says an aggregate is answered
     * by the module that owns the rows rather than queried across the boundary. They return numbers
     * on purpose — nothing about anybody's exercises can travel out on a {@code long}.
     */
    @Test
    void exposesExactlyTheApprovedMethods() {
        assertThat(Arrays.stream(ExerciseFacade.class.getDeclaredMethods())
                .map(method -> method.getName())
                .sorted()
                .toList())
                .containsExactly(
                        "countCommonExercises",
                        "countPendingSubmissions",
                        "findAllById",
                        "findById",
                        "isUsableBy");
    }
}
