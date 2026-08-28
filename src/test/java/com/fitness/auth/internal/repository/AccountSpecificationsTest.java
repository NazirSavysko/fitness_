package com.fitness.auth.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The administration search matches what was typed.
 *
 * <p>This exists because it did not, once: the pattern went to the database unescaped, so an
 * administrator searching for {@code %} was handed every account in the system.
 */
class AccountSpecificationsTest {

    @Test
    void anOrdinaryFragmentBecomesAContainsMatch() {
        assertThat(AccountSpecifications.likePattern("member")).isEqualTo("%member%");
    }

    @Test
    void surroundingSpaceIsIgnored() {
        assertThat(AccountSpecifications.likePattern("  member  ")).isEqualTo("%member%");
    }

    @Test
    @DisplayName("A per-cent sign is a per-cent sign, not everybody")
    void theWildcardsAPersonCanTypeAreEscaped() {
        assertThat(AccountSpecifications.likePattern("%")).isEqualTo("%!%%");
        assertThat(AccountSpecifications.likePattern("_")).isEqualTo("%!_%");
        assertThat(AccountSpecifications.likePattern("a%b_c")).isEqualTo("%a!%b!_c%");
    }

    /** The escape character itself, or the escaping would be defeated by typing it. */
    @Test
    void theEscapeCharacterIsEscapedFirst() {
        assertThat(AccountSpecifications.likePattern("!%")).isEqualTo("%!!!%%");
    }
}
