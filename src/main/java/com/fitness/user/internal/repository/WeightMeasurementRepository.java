package com.fitness.user.internal.repository;

import com.fitness.user.internal.domain.WeightMeasurement;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WeightMeasurementRepository extends JpaRepository<WeightMeasurement, UUID> {

    Optional<WeightMeasurement> findByIdAndUserId(UUID id, UUID userId);

    Optional<WeightMeasurement> findFirstByUserIdOrderByMeasuredAtDescIdDesc(UUID userId);

    /**
     * Newest first, and the identifier breaks ties so that two measurements recorded in the same
     * instant cannot swap places between one page and the next.
     */
    Page<WeightMeasurement> findByUserIdOrderByMeasuredAtDescIdDesc(UUID userId, Pageable pageable);
}
