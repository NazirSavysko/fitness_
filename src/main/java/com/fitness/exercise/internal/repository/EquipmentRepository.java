package com.fitness.exercise.internal.repository;

import com.fitness.exercise.internal.domain.Equipment;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface EquipmentRepository extends JpaRepository<Equipment, UUID> {

    Optional<Equipment> findByCodeAndActiveTrue(String code);

    Optional<Equipment> findByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCase(String code);

    List<Equipment> findAllByIdInAndActiveTrue(Collection<UUID> ids);

    List<Equipment> findAllByCodeInAndActiveTrue(Collection<String> codes);

    List<Equipment> findAllByActiveTrueOrderByOrderIndexAscIdAsc();

    List<Equipment> findAllByOrderByOrderIndexAscIdAsc();

    Page<Equipment> findAllByActiveTrue(Pageable pageable);
}
