package com.fitness.exercise.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitness.shared.error.BadRequestException;
import com.fitness.shared.error.PreconditionRequiredException;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class ExerciseEtagSupportTest {

    @Test
    void acceptsOneStrongNumericTag() {
        assertThat(ExerciseEtagSupport.requireVersion("\"42\"")).isEqualTo(42L);
        assertThat(ExerciseEtagSupport.fromVersion(42L)).isEqualTo("\"42\"");
    }

    @Test
    void requiresIfMatch() {
        assertThatThrownBy(() -> ExerciseEtagSupport.requireVersion(null))
                .isInstanceOf(PreconditionRequiredException.class);
    }

    @ParameterizedTest
    @MethodSource("invalidTags")
    void rejectsWeakWildcardMultipleAndMalformedTags(String tag) {
        assertThatThrownBy(() -> ExerciseEtagSupport.requireVersion(tag))
                .isInstanceOf(BadRequestException.class);
    }

    private static Stream<String> invalidTags() {
        return Stream.of("W/\"1\"", "*", "\"1\", \"2\"", "1", "\"x\"", "\"\"", "\"999999999999999999999\"");
    }
}
