package com.fitness.user.internal.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The name half of the administration account search (docs/13 §13.1).
 *
 * <p>The same escaping as the address half, and for the same reason: unescaped, a search for
 * {@code %} matched every profile, and those identifiers then came back to the account list as "all
 * of them". Escaping one half and not the other left the hole open.
 */
class UserNameSearchPatternTest {

    @Test
    void aNameBecomesALowercaseContainsMatch() {
        assertThat(JpaUserFacade.likePattern("Лавлейс")).isEqualTo("%лавлейс%");
    }

    @Test
    @DisplayName("A per-cent sign is a per-cent sign, not everybody")
    void theWildcardsAPersonCanTypeAreEscaped() {
        assertThat(JpaUserFacade.likePattern("%")).isEqualTo("%!%%");
        assertThat(JpaUserFacade.likePattern("_")).isEqualTo("%!_%");
    }

    @Test
    void theEscapeCharacterIsEscapedFirst() {
        assertThat(JpaUserFacade.likePattern("!")).isEqualTo("%!!%");
    }
}
