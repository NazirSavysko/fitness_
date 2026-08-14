package com.fitness.user.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fitness.auth.api.ApplicationRole;
import com.fitness.auth.api.CurrentUser;
import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.user.internal.domain.WeightMeasurement;
import com.fitness.user.internal.repository.WeightMeasurementRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class WeightServiceTest {

    private static final Instant NOW = Instant.parse("2026-08-14T12:00:00Z");

    private final UUID userId = UUID.randomUUID();
    private CurrentUserProvider currentUserProvider;
    private UserProvisioningService provisioningService;
    private WeightMeasurementRepository repository;
    private WeightService service;

    @BeforeEach
    void setUp() {
        currentUserProvider = mock(CurrentUserProvider.class);
        provisioningService = mock(UserProvisioningService.class);
        repository = mock(WeightMeasurementRepository.class);
        when(currentUserProvider.requireCurrentUser()).thenReturn(new CurrentUser(
                userId, "user@example.test", true, Set.of(ApplicationRole.USER)));
        service = new WeightService(
                currentUserProvider,
                provisioningService,
                repository,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }

    @Test
    void readsSingleMeasurementThroughTheOwnerScopedQueryAndReadsLatest() {
        UUID requestedId = UUID.randomUUID();
        WeightMeasurement requested = measurement(requestedId, NOW.minusSeconds(20), "82.500");
        WeightMeasurement latest = measurement(UUID.randomUUID(), NOW.minusSeconds(5), "82.300");
        when(repository.findByIdAndUserId(requestedId, userId)).thenReturn(Optional.of(requested));
        when(repository.findFirstByUserIdOrderByMeasuredAtDescIdDesc(userId))
                .thenReturn(Optional.of(latest));

        assertThat(service.getCurrentWeight(requestedId).id()).isEqualTo(requestedId);
        assertThat(service.getLatestCurrentWeight()).get()
                .extracting(WeightEntryView::id)
                .isEqualTo(latest.id());

        verify(repository).findByIdAndUserId(requestedId, userId);
        verify(repository).findFirstByUserIdOrderByMeasuredAtDescIdDesc(userId);
    }

    @Test
    void emitsOpaqueCursorAndUsesItsFullMeasuredAtAndIdKeyOnTheNextPage() {
        WeightMeasurement first = measurement(
                UUID.fromString("0198a471-f400-7000-8000-000000000003"),
                NOW.minusSeconds(1), "80.100");
        WeightMeasurement second = measurement(
                UUID.fromString("0198a471-f400-7000-8000-000000000002"),
                NOW.minusSeconds(2), "80.200");
        WeightMeasurement third = measurement(
                UUID.fromString("0198a471-f400-7000-8000-000000000001"),
                NOW.minusSeconds(3), "80.300");
        when(repository.findFirstPage(userId, 3)).thenReturn(List.of(first, second, third));

        WeightPage page = service.getCurrentWeights(null, 2);

        assertThat(page.entries()).extracting(WeightEntryView::id)
                .containsExactly(first.id(), second.id());
        assertThat(page.hasMore()).isTrue();
        assertThat(page.nextCursor()).isNotBlank();

        when(repository.findPageAfter(userId, second.measuredAt(), second.id(), 3))
                .thenReturn(List.of(third));
        WeightPage next = service.getCurrentWeights(page.nextCursor(), 2);

        assertThat(next.entries()).extracting(WeightEntryView::id).containsExactly(third.id());
        assertThat(next.hasMore()).isFalse();
        assertThat(next.nextCursor()).isNull();
        verify(repository).findPageAfter(userId, second.measuredAt(), second.id(), 3);
    }

    private WeightMeasurement measurement(UUID id, Instant measuredAt, String weightKg) {
        WeightMeasurement measurement = mock(WeightMeasurement.class);
        when(measurement.id()).thenReturn(id);
        when(measurement.userId()).thenReturn(userId);
        when(measurement.weightKg()).thenReturn(new BigDecimal(weightKg));
        when(measurement.measuredAt()).thenReturn(measuredAt);
        when(measurement.createdAt()).thenReturn(NOW);
        return measurement;
    }
}
