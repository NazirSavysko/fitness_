package com.fitness.exercise.internal.repository;

import com.fitness.exercise.internal.domain.MuscleGroup;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class MuscleGroupRepositoryAccess {

    private final MuscleGroupRepository repository;

    public boolean existsActive(UUID id) {
        return repository.existsByIdAndActiveTrue(id);
    }

    public boolean existsCode(String code) {
        return repository.existsByCodeIgnoreCase(code);
    }

    public Optional<MuscleGroup> findById(UUID id) {
        return repository.findById(id);
    }

    public Optional<MuscleGroup> findActiveById(UUID id) {
        return repository.findByIdAndActiveTrue(id);
    }

    public Optional<MuscleGroup> findActiveByCode(String code) {
        return repository.findByCodeAndActiveTrue(code);
    }

    public List<MuscleGroup> findActiveByIds(Collection<UUID> ids) {
        return ids.isEmpty() ? List.of() : repository.findAllByIdInAndActiveTrue(ids);
    }

    public List<MuscleGroup> findActiveByCodes(Collection<String> codes) {
        return codes.isEmpty() ? List.of() : repository.findAllByCodeInAndActiveTrue(codes);
    }

    public List<MuscleGroup> findAllActive() {
        return repository.findAllByActiveTrueOrderByOrderIndexAscIdAsc();
    }

    public List<MuscleGroup> findAll() {
        return repository.findAllByOrderByOrderIndexAscIdAsc();
    }

    public Page<MuscleGroup> findPage(Pageable pageable) {
        return repository.findAll(pageable);
    }

    public Page<MuscleGroup> findActivePage(Pageable pageable) {
        return repository.findAllByActiveTrue(pageable);
    }

    public MuscleGroup save(MuscleGroup group) {
        return repository.save(group);
    }
}
