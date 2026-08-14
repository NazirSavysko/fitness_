package com.fitness.user.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitness.shared.error.BadRequestException;
import com.fitness.shared.error.PreconditionRequiredException;
import org.junit.jupiter.api.Test;

class EtagSupportTest {

    @Test
    void requireVersion_strongNumericEtag_returnsVersion() {
        assertThat(EtagSupport.requireVersion("\"42\"")).isEqualTo(42L);
    }

    @Test
    void requireVersion_missingHeader_throwsPreconditionRequired() {
        assertThatThrownBy(() -> EtagSupport.requireVersion(null))
                .isInstanceOf(PreconditionRequiredException.class);
    }

    @Test
    void requireVersion_weakOrWildcardEtag_rejectsIt() {
        assertThatThrownBy(() -> EtagSupport.requireVersion("W/\"1\""))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> EtagSupport.requireVersion("*"))
                .isInstanceOf(BadRequestException.class);
    }
}
