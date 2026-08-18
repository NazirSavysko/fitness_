package com.fitness.workout.internal.repository;

import com.fitness.workout.api.RecordType;
import com.fitness.workout.internal.domain.PersonalRecord;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface PersonalRecordRepository extends JpaRepository<PersonalRecord, UUID> {

    /** A direct hit on the unique key of docs/23 §23.10. */
    Optional<PersonalRecord> findByUserIdAndExerciseIdAndRecordType(
            UUID userId, UUID exerciseId, RecordType recordType);

    List<PersonalRecord> findByUserIdAndExerciseIdIn(UUID userId, Collection<UUID> exerciseIds);

    Page<PersonalRecord> findByUserIdOrderByAchievedAtDescIdDesc(UUID userId, Pageable pageable);

    List<PersonalRecord> findByUserIdAndExerciseId(UUID userId, UUID exerciseId);

    void deleteByUserId(UUID userId);
}
