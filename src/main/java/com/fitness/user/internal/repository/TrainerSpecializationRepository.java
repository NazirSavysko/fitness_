package com.fitness.user.internal.repository;

import com.fitness.user.internal.domain.TrainerSpecialization;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TrainerSpecializationRepository extends JpaRepository<TrainerSpecialization, UUID> {

    List<TrainerSpecialization> findByActiveTrueOrderBySortOrderAscIdAsc();

    List<TrainerSpecialization> findByIdInAndActiveTrue(Collection<UUID> ids);

    /** Everything, active or not: the administration list of docs/13 §13.1 shows both. */
    Page<TrainerSpecialization> findAllByOrderBySortOrderAscIdAsc(Pageable pageable);

    boolean existsByCode(String code);
}
