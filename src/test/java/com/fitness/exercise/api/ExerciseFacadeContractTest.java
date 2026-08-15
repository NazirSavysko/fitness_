package com.fitness.exercise.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class ExerciseFacadeContractTest {

    @Test
    void exposesExactlyTheThreeApprovedMethods() {
        assertThat(Arrays.stream(ExerciseFacade.class.getDeclaredMethods())
                .map(method -> method.getName())
                .sorted()
                .toList())
                .containsExactly("findAllById", "findById", "isUsableBy");
    }
}
