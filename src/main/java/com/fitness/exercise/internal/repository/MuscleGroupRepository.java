package com.fitness.exercise.internal.repository;

import com.fitness.exercise.internal.domain.MuscleGroup;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface MuscleGroupRepository extends JpaRepository<MuscleGroup, UUID> {

    boolean existsByIdAndActiveTrue(UUID id);

    Optional<MuscleGroup> findByIdAndActiveTrue(UUID id);

    Optional<MuscleGroup> findByCodeAndActiveTrue(String code);

    Optional<MuscleGroup> findByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCase(String code);

    List<MuscleGroup> findAllByIdInAndActiveTrue(Collection<UUID> ids);

    List<MuscleGroup> findAllByCodeInAndActiveTrue(Collection<String> codes);

    List<MuscleGroup> findAllByActiveTrueOrderByOrderIndexAscIdAsc();

    List<MuscleGroup> findAllByOrderByOrderIndexAscIdAsc();

    Page<MuscleGroup> findAllByActiveTrue(Pageable pageable);
}
