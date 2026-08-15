package com.fitness.exercise.internal.service;

import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.exercise.internal.domain.Equipment;
import com.fitness.exercise.internal.domain.MuscleGroup;
import com.fitness.exercise.internal.repository.EquipmentRepositoryAccess;
import com.fitness.exercise.internal.repository.MuscleGroupRepositoryAccess;
import com.fitness.shared.error.BadRequestException;
import com.fitness.shared.error.ConflictException;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.NotFoundException;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ExerciseReferenceService {

    private final MuscleGroupRepositoryAccess muscleGroups;
    private final EquipmentRepositoryAccess equipment;
    private final CurrentUserProvider currentUsers;

    @Transactional(readOnly = true)
    public boolean isKnownMuscleGroup(UUID id) {
        return muscleGroups.existsActive(id);
    }

    @Transactional(readOnly = true)
    public Set<UUID> unknownEquipmentIds(Collection<UUID> ids) {
        Set<UUID> unknown = new LinkedHashSet<>(ids);
        equipment.findActiveByIds(ids).forEach(item -> unknown.remove(item.getId()));
        return Set.copyOf(unknown);
    }

    @Transactional(readOnly = true)
    public Set<String> activeEquipmentCodes(Collection<UUID> ids) {
        return equipment.findActiveByIds(ids).stream()
                .map(Equipment::getCode)
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    @Transactional(readOnly = true)
    public Page<ReferenceView> listActiveMuscleGroups(Pageable pageable) {
        currentUsers.requireCurrentUser();
        return muscleGroups.findActivePage(referencePage(pageable))
                .map(ExerciseReferenceService::view);
    }

    @Transactional(readOnly = true)
    public Page<ReferenceView> listActiveEquipment(Pageable pageable) {
        currentUsers.requireCurrentUser();
        return equipment.findActivePage(referencePage(pageable))
                .map(ExerciseReferenceService::view);
    }

    @Transactional(readOnly = true)
    public Page<ReferenceView> listAllMuscleGroups(Pageable pageable) {
        requireAdministrator();
        return muscleGroups.findPage(referencePage(pageable))
                .map(ExerciseReferenceService::view);
    }

    @Transactional(readOnly = true)
    public Page<ReferenceView> listAllEquipment(Pageable pageable) {
        requireAdministrator();
        return equipment.findPage(referencePage(pageable))
                .map(ExerciseReferenceService::view);
    }

    @Transactional(readOnly = true)
    public ReferenceView getMuscleGroup(UUID id) {
        requireAdministrator();
        return muscleGroups.findById(id).map(ExerciseReferenceService::view)
                .orElseThrow(() -> referenceNotFound("Muscle group"));
    }

    @Transactional(readOnly = true)
    public ReferenceView getEquipment(UUID id) {
        requireAdministrator();
        return equipment.findById(id).map(ExerciseReferenceService::view)
                .orElseThrow(() -> referenceNotFound("Equipment"));
    }

    @Transactional
    public ReferenceView createMuscleGroup(ReferenceCommand command) {
        requireAdministrator();
        String code = normalizeCode(command.code());
        if (muscleGroups.existsCode(code)) {
            throw new ConflictException(ErrorCode.DATA_CONFLICT, "Muscle group code already exists");
        }
        MuscleGroup group = new MuscleGroup(
                UUID.randomUUID(), code, command.name(), command.bodyPart(), command.orderIndex());
        group.revise(command.name(), command.bodyPart(), command.orderIndex(), command.active());
        return view(muscleGroups.save(group));
    }

    @Transactional
    public ReferenceView updateMuscleGroup(UUID id, ReferenceCommand command) {
        requireAdministrator();
        MuscleGroup group = muscleGroups.findById(id).orElseThrow(() -> referenceNotFound("Muscle group"));
        if (!group.getCode().equalsIgnoreCase(command.code())) {
            throw new BadRequestException(ErrorCode.INVALID_EXERCISE_REFERENCE,
                    "Reference codes are immutable");
        }
        group.revise(command.name(), command.bodyPart(), command.orderIndex(), command.active());
        return view(group);
    }

    @Transactional
    public ReferenceView deactivateMuscleGroup(UUID id) {
        requireAdministrator();
        MuscleGroup group = muscleGroups.findById(id).orElseThrow(() -> referenceNotFound("Muscle group"));
        group.revise(group.getName(), group.getBodyPart(), group.getOrderIndex(), false);
        return view(group);
    }

    @Transactional
    public ReferenceView createEquipment(ReferenceCommand command) {
        requireAdministrator();
        String code = normalizeCode(command.code());
        if (equipment.existsCode(code)) {
            throw new ConflictException(ErrorCode.DATA_CONFLICT, "Equipment code already exists");
        }
        Equipment item = new Equipment(UUID.randomUUID(), code, command.name(), command.orderIndex());
        item.revise(command.name(), command.orderIndex(), command.active());
        return view(equipment.save(item));
    }

    @Transactional
    public ReferenceView updateEquipment(UUID id, ReferenceCommand command) {
        requireAdministrator();
        Equipment item = equipment.findById(id).orElseThrow(() -> referenceNotFound("Equipment"));
        if (!item.getCode().equalsIgnoreCase(command.code())) {
            throw new BadRequestException(ErrorCode.INVALID_EXERCISE_REFERENCE,
                    "Reference codes are immutable");
        }
        item.revise(command.name(), command.orderIndex(), command.active());
        return view(item);
    }

    @Transactional
    public ReferenceView deactivateEquipment(UUID id) {
        requireAdministrator();
        Equipment item = equipment.findById(id).orElseThrow(() -> referenceNotFound("Equipment"));
        item.revise(item.getName(), item.getOrderIndex(), false);
        return view(item);
    }

    @Transactional(readOnly = true)
    public MuscleGroup requireActiveMuscleGroup(UUID id) {
        return muscleGroups.findActiveById(id).orElseThrow(() -> referenceNotFound("Muscle group"));
    }

    @Transactional(readOnly = true)
    public MuscleGroup requireActiveMuscleGroupByCode(String code) {
        return muscleGroups.findActiveByCode(normalizeCode(code))
                .orElseThrow(() -> referenceNotFound("Muscle group"));
    }

    @Transactional(readOnly = true)
    public List<MuscleGroup> requireActiveMuscleGroups(Collection<UUID> ids) {
        List<MuscleGroup> found = muscleGroups.findActiveByIds(ids);
        if (found.size() != new LinkedHashSet<>(ids).size()) {
            throw referenceNotFound("One or more secondary muscle groups");
        }
        return found;
    }

    @Transactional(readOnly = true)
    public List<MuscleGroup> requireActiveMuscleGroupsByCodes(Collection<String> codes) {
        Set<String> normalized = codes.stream().map(ExerciseReferenceService::normalizeCode)
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
        List<MuscleGroup> found = muscleGroups.findActiveByCodes(normalized);
        if (found.size() != normalized.size()) {
            throw referenceNotFound("One or more secondary muscle groups");
        }
        return found;
    }

    @Transactional(readOnly = true)
    public List<Equipment> requireActiveEquipment(Collection<UUID> ids) {
        List<Equipment> found = equipment.findActiveByIds(ids);
        if (found.size() != new LinkedHashSet<>(ids).size() || found.isEmpty()) {
            throw referenceNotFound("One or more equipment values");
        }
        return found;
    }

    @Transactional(readOnly = true)
    public List<Equipment> requireActiveEquipmentByCodes(Collection<String> codes) {
        Set<String> normalized = codes.stream().map(ExerciseReferenceService::normalizeCode)
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
        List<Equipment> found = equipment.findActiveByCodes(normalized);
        if (found.size() != normalized.size() || found.isEmpty()) {
            throw referenceNotFound("One or more equipment values");
        }
        return found;
    }

    private static String normalizeCode(String code) {
        String value = code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
        if (!value.matches("[A-Z][A-Z0-9_]{1,63}")) {
            throw new BadRequestException(ErrorCode.INVALID_EXERCISE_REFERENCE, "Reference code is invalid");
        }
        return value;
    }

    private void requireAdministrator() {
        ExerciseAccessRules.requireAdministrator(currentUsers.requireCurrentUser());
    }

    private static Pageable referencePage(Pageable requested) {
        int size = Math.max(1, Math.min(requested.getPageSize(), 100));
        return PageRequest.of(Math.max(0, requested.getPageNumber()), size,
                Sort.by("orderIndex").ascending().and(Sort.by("id").ascending()));
    }

    private static NotFoundException referenceNotFound(String subject) {
        return new NotFoundException(ErrorCode.INVALID_EXERCISE_REFERENCE, subject + " was not found or is inactive");
    }

    private static ReferenceView view(MuscleGroup group) {
        return new ReferenceView(group.getId(), group.getCode(), group.getName(), group.getBodyPart(),
                group.isActive(), group.getOrderIndex());
    }

    private static ReferenceView view(Equipment item) {
        return new ReferenceView(item.getId(), item.getCode(), item.getName(), null,
                item.isActive(), item.getOrderIndex());
    }
}
