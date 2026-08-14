package com.fitness.user.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.fitness.shared.error.ApiException;
import com.fitness.shared.error.ErrorCode;
import com.fitness.user.internal.service.SpecializationView;

class SpecializationCursorTest {

    private static final SpecializationView FIRST = specialization(
            "00000000-0000-0000-0000-000000000001", "strength", 10);
    private static final SpecializationView SECOND = specialization(
            "00000000-0000-0000-0000-000000000002", "rehabilitation", 20);
    private static final SpecializationView THIRD = specialization(
            "00000000-0000-0000-0000-000000000003", "beginner", 30);
    private static final List<SpecializationView> VALUES = List.of(FIRST, SECOND, THIRD);

    @Test
    void page_firstThenNextCursor_returnsEachValueOnceInOrder() {
        CursorPageResponse<SpecializationView> firstPage = SpecializationCursor.page(VALUES, null, 2);

        assertThat(firstPage.items()).containsExactly(FIRST, SECOND);
        assertThat(firstPage.hasMore()).isTrue();
        assertThat(firstPage.nextCursor()).isNotBlank();

        CursorPageResponse<SpecializationView> secondPage =
                SpecializationCursor.page(VALUES, firstPage.nextCursor(), 2);
        assertThat(secondPage.items()).containsExactly(THIRD);
        assertThat(secondPage.hasMore()).isFalse();
        assertThat(secondPage.nextCursor()).isNull();
    }

    @Test
    void page_cursorWhoseItemWasRemoved_resumesAfterSortKey() {
        CursorPageResponse<SpecializationView> firstPage = SpecializationCursor.page(VALUES, null, 1);

        CursorPageResponse<SpecializationView> resumed =
                SpecializationCursor.page(List.of(SECOND, THIRD), firstPage.nextCursor(), 10);

        assertThat(resumed.items()).containsExactly(SECOND, THIRD);
    }

    @Test
    void page_malformedCursor_rejectsWithStableCode() {
        assertThatThrownBy(() -> SpecializationCursor.page(VALUES, "not-base64!", 2))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).code())
                        .isEqualTo(ErrorCode.INVALID_CURSOR));
    }

    private static SpecializationView specialization(String id, String code, int order) {
        return new SpecializationView(UUID.fromString(id), code, code, order);
    }
}
