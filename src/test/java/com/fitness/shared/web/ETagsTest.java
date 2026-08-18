package com.fitness.shared.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitness.shared.error.BadRequestException;
import com.fitness.shared.error.PreconditionRequiredException;
import org.junit.jupiter.api.Test;

class ETagsTest {

    @Test
    void requireVersion_strongNumericEtag_returnsVersion() {
        assertThat(ETags.requireVersion("\"42\"")).isEqualTo(42L);
    }

    @Test
    void requireVersion_missingHeader_throwsPreconditionRequired() {
        assertThatThrownBy(() -> ETags.requireVersion(null))
                .isInstanceOf(PreconditionRequiredException.class);
    }

    @Test
    void requireVersion_weakOrWildcardEtag_rejectsIt() {
        assertThatThrownBy(() -> ETags.requireVersion("W/\"1\""))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> ETags.requireVersion("*"))
                .isInstanceOf(BadRequestException.class);
    }
}
