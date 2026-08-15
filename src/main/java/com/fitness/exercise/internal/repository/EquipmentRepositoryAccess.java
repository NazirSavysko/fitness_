package com.fitness.exercise.internal.repository;

import com.fitness.exercise.internal.domain.Equipment;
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
public class EquipmentRepositoryAccess {

    private final EquipmentRepository repository;

    public boolean existsCode(String code) {
        return repository.existsByCodeIgnoreCase(code);
    }

    public Optional<Equipment> findById(UUID id) {
        return repository.findById(id);
    }

    public Optional<Equipment> findActiveByCode(String code) {
        return repository.findByCodeAndActiveTrue(code);
    }

    public List<Equipment> findActiveByIds(Collection<UUID> ids) {
        return ids.isEmpty() ? List.of() : repository.findAllByIdInAndActiveTrue(ids);
    }

    public List<Equipment> findActiveByCodes(Collection<String> codes) {
        return codes.isEmpty() ? List.of() : repository.findAllByCodeInAndActiveTrue(codes);
    }

    public List<Equipment> findAllActive() {
        return repository.findAllByActiveTrueOrderByOrderIndexAscIdAsc();
    }

    public List<Equipment> findAll() {
        return repository.findAllByOrderByOrderIndexAscIdAsc();
    }

    public Page<Equipment> findPage(Pageable pageable) {
        return repository.findAll(pageable);
    }

    public Page<Equipment> findActivePage(Pageable pageable) {
        return repository.findAllByActiveTrue(pageable);
    }

    public Equipment save(Equipment item) {
        return repository.save(item);
    }
}
