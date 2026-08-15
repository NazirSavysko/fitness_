package com.fitness.exercise.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class KeyboardLayoutVariantsTest {

    @Test
    void includesRussianAndUkrainianWordsTypedOnEnglishLayout() {
        assertThat(KeyboardLayoutVariants.of(";bv")).contains("жим");
        assertThat(KeyboardLayoutVariants.of(";bv ktkfxb")).contains("жим лежачи");
    }

    @Test
    void includesEnglishWordTypedOnCyrillicLayout() {
        assertThat(KeyboardLayoutVariants.of("згыргз")).contains("pushup");
    }
}
