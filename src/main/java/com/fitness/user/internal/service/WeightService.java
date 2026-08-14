package com.fitness.user.internal.service;

import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.shared.error.BadRequestException;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.NotFoundException;
import com.fitness.user.internal.domain.WeightMeasurement;
import com.fitness.user.internal.mapper.UserMapper;
import com.fitness.user.internal.repository.WeightMeasurementRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WeightService {

    private static final int MAXIMUM_PAGE_SIZE = 100;

    private final CurrentUserProvider currentUserProvider;
    private final UserProvisioningService provisioningService;
    private final WeightMeasurementRepository measurementRepository;
    private final Clock clock;

    public WeightService(
            CurrentUserProvider currentUserProvider,
            UserProvisioningService provisioningService,
            WeightMeasurementRepository measurementRepository,
            Clock clock
    ) {
        this.currentUserProvider = currentUserProvider;
        this.provisioningService = provisioningService;
        this.measurementRepository = measurementRepository;
        this.clock = clock;
    }

    @Transactional
    public WeightEntryView addCurrentWeight(AddWeightCommand command) {
        Objects.requireNonNull(command, "command");
        UUID userId = currentUserProvider.requireCurrentUser().userId();
        provisioningService.ensureProvisioned(userId);
        BigDecimal suppliedWeight = command.weightKg();
        if (suppliedWeight == null) {
            throw UserRules.validation("weightKg must not be null");
        }
        BigDecimal weightKg = UserRules.weightKg(suppliedWeight);
        Instant now = clock.instant();
        Instant measuredAt = UserRules.measuredAt(command.measuredAt(), now);
        WeightMeasurement measurement = new WeightMeasurement(userId, weightKg, measuredAt, now);
        return UserMapper.toWeightEntryView(measurementRepository.saveAndFlush(measurement));
    }

    @Transactional(readOnly = true)
    public WeightEntryView getCurrentWeight(UUID measurementId) {
        UUID userId = currentUserProvider.requireCurrentUser().userId();
        return UserMapper.toWeightEntryView(measurementRepository
                .findByIdAndUserId(measurementId, userId)
                .orElseThrow(WeightService::measurementNotFound));
    }

    @Transactional(readOnly = true)
    public Optional<WeightEntryView> getLatestCurrentWeight() {
        UUID userId = currentUserProvider.requireCurrentUser().userId();
        return measurementRepository.findFirstByUserIdOrderByMeasuredAtDescIdDesc(userId)
                .map(UserMapper::toWeightEntryView);
    }

    @Transactional(readOnly = true)
    public WeightPage getCurrentWeights(@Nullable String cursor, int limit) {
        UUID userId = currentUserProvider.requireCurrentUser().userId();
        if (limit < 1 || limit > MAXIMUM_PAGE_SIZE) {
            throw new BadRequestException(
                    ErrorCode.INVALID_PAGE_SIZE,
                    "limit must be between 1 and " + MAXIMUM_PAGE_SIZE
            );
        }

        List<WeightMeasurement> rows;
        if (cursor == null || cursor.isBlank()) {
            rows = measurementRepository.findFirstPage(userId, limit + 1);
        } else {
            WeightCursorCodec.WeightCursor decoded = WeightCursorCodec.decode(cursor);
            rows = measurementRepository.findPageAfter(
                    userId, decoded.measuredAt(), decoded.id(), limit + 1);
        }

        boolean hasMore = rows.size() > limit;
        List<WeightMeasurement> selected = hasMore ? rows.subList(0, limit) : rows;
        List<WeightEntryView> entries = selected.stream()
                .map(UserMapper::toWeightEntryView)
                .toList();
        String nextCursor = hasMore
                ? WeightCursorCodec.encode(toCursor(selected.getLast()))
                : null;
        return new WeightPage(entries, nextCursor, hasMore);
    }

    private static WeightCursorCodec.WeightCursor toCursor(WeightMeasurement measurement) {
        return new WeightCursorCodec.WeightCursor(measurement.measuredAt(), measurement.id());
    }

    private static NotFoundException measurementNotFound() {
        return new NotFoundException(
                ErrorCode.WEIGHT_MEASUREMENT_NOT_FOUND,
                "Weight measurement was not found"
        );
    }
}
