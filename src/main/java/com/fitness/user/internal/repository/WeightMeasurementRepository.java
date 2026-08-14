package com.fitness.user.internal.repository;

import com.fitness.user.internal.domain.WeightMeasurement;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WeightMeasurementRepository extends JpaRepository<WeightMeasurement, UUID> {

    Optional<WeightMeasurement> findByIdAndUserId(UUID id, UUID userId);

    Optional<WeightMeasurement> findFirstByUserIdOrderByMeasuredAtDescIdDesc(UUID userId);

    @Query(value = """
            SELECT measurement.*
            FROM user_data.user_weight_measurement measurement
            WHERE measurement.user_id = :userId
            ORDER BY measurement.measured_at DESC, measurement.id DESC
            LIMIT :limit
            """, nativeQuery = true)
    List<WeightMeasurement> findFirstPage(
            @Param("userId") UUID userId,
            @Param("limit") int limit
    );

    @Query(value = """
            SELECT measurement.*
            FROM user_data.user_weight_measurement measurement
            WHERE measurement.user_id = :userId
              AND (
                    measurement.measured_at < :measuredAt
                    OR (measurement.measured_at = :measuredAt AND measurement.id < :id)
                  )
            ORDER BY measurement.measured_at DESC, measurement.id DESC
            LIMIT :limit
            """, nativeQuery = true)
    List<WeightMeasurement> findPageAfter(
            @Param("userId") UUID userId,
            @Param("measuredAt") Instant measuredAt,
            @Param("id") UUID id,
            @Param("limit") int limit
    );
}
