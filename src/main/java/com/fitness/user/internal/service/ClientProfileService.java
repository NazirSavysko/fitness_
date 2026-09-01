package com.fitness.user.internal.service;

import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.NotFoundException;
import com.fitness.user.internal.domain.UserProfile;
import com.fitness.user.internal.domain.WeightMeasurement;
import com.fitness.user.internal.mapper.UserMapper;
import com.fitness.user.internal.repository.UserProfileRepository;
import com.fitness.user.internal.repository.WeightMeasurementRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The fitness half of the client card (docs/09 §9.4 step 2).
 *
 * <p>It performs no access check of its own and that is deliberate: the check is
 * {@code ClientAccessGuard} in {@code coaching}, run by an interceptor in front of every route
 * carrying a {@code clientId}. This module sits at level 2 and {@code coaching} at level 3, so
 * asking the question here would invert the hierarchy — docs/49 §3 forbids exactly that, and docs/02
 * §2.4 wants the answer in one place rather than copied into every module that needs it.
 */
@Service
@RequiredArgsConstructor
public class ClientProfileService {

    /** How many measurements the trend looks back over. Enough to be a direction, not a graph. */
    private static final int TREND_SAMPLE = 5;

    private final UserProfileRepository profiles;
    private final WeightMeasurementRepository weights;
    private final Clock clock;

    @Transactional(readOnly = true)
    public ClientProfileView of(UUID clientId) {
        UserProfile profile = profiles.findById(clientId).orElseThrow(() -> new NotFoundException(
                ErrorCode.USER_PROFILE_NOT_FOUND, "User profile was not found"));
        List<WeightMeasurement> recent = weights
                .findByUserIdOrderByMeasuredAtDescIdDesc(clientId, PageRequest.ofSize(TREND_SAMPLE))
                .getContent();

        WeightMeasurement latest = recent.isEmpty() ? null : recent.getFirst();
        return new ClientProfileView(
                clientId,
                UserMapper.displayNameOf(profile),
                ageOf(profile.birthDate()),
                profile.heightCm(),
                latest == null ? null : latest.weightKg(),
                latest == null ? null : latest.measuredAt(),
                trendOf(recent),
                profile.goal(),
                profile.experienceLevel(),
                profile.photoMediaId());
    }

    private @Nullable Integer ageOf(@Nullable LocalDate birthDate) {
        if (birthDate == null) {
            return null;
        }
        return Period.between(birthDate, LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC))
                .getYears();
    }

    /**
     * How the weight has moved across the recent measurements: newest minus oldest of the sample.
     *
     * <p>Positive means it is going up. A single measurement is not a trend and answers null rather
     * than zero — zero would read as "steady", which is a different and unearned claim.
     */
    private static @Nullable BigDecimal trendOf(List<WeightMeasurement> newestFirst) {
        if (newestFirst.size() < 2) {
            return null;
        }
        return newestFirst.getFirst().weightKg().subtract(newestFirst.getLast().weightKg());
    }
}
