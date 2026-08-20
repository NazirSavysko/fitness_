package com.fitness.admin.internal.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class AdminActionTest {

    /** docs/13 §13.4: blocking is the action the person on the other end is owed an explanation for. */
    @Test
    void onlyBlockingDemandsAReason() {
        assertThat(AdminAction.BLOCK_ACCOUNT.requiresReason()).isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = AdminAction.class, mode = EnumSource.Mode.EXCLUDE, names = "BLOCK_ACCOUNT")
    void nothingElseDoes(AdminAction action) {
        assertThat(action.requiresReason()).isFalse();
    }
}
