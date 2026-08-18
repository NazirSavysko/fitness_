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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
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

    /**
     * docs/24 §24.4 item 12 asks the client for one pagination mechanism, so this is served in the
     * same offset envelope as every other list. Weight history is a screen a person pages through,
     * not a feed, and measurements are appended rarely enough that a row cannot shift under the
     * reader between one page and the next.
     */
    @Transactional(readOnly = true)
    public Page<WeightEntryView> getCurrentWeights(int page, int size) {
        UUID userId = currentUserProvider.requireCurrentUser().userId();
        if (size < 1 || size > MAXIMUM_PAGE_SIZE) {
            throw new BadRequestException(
                    ErrorCode.INVALID_PAGE_SIZE,
                    "size must be between 1 and " + MAXIMUM_PAGE_SIZE
            );
        }
        return measurementRepository
                .findByUserIdOrderByMeasuredAtDescIdDesc(userId, PageRequest.of(page, size))
                .map(UserMapper::toWeightEntryView);
    }

    private static NotFoundException measurementNotFound() {
        return new NotFoundException(
                ErrorCode.WEIGHT_MEASUREMENT_NOT_FOUND,
                "Weight measurement was not found"
        );
    }
}
