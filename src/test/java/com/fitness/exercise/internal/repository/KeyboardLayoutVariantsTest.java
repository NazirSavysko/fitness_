package com.fitness.exercise.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class KeyboardLayoutVariantsTest {

    @Test
    void includesRussianAndUkrainianWordsTypedOnEnglishLayout() {
        // «лежачи» on an English layout is kt;fxb — ж sits on the semicolon, not on k.
        assertThat(KeyboardLayoutVariants.of(";bv")).contains("жим");
        assertThat(KeyboardLayoutVariants.of(";bv kt;fxb")).contains("жим лежачи");
    }

    @Test
    void includesEnglishWordTypedOnCyrillicLayout() {
        assertThat(KeyboardLayoutVariants.of("згыргз")).contains("pushup");
    }
}
