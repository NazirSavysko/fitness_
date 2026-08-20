package com.fitness.user.internal.service;

import com.fitness.shared.error.BadRequestException;
import com.fitness.shared.error.ConflictException;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.NotFoundException;
import com.fitness.user.internal.domain.TrainerSpecialization;
import com.fitness.user.internal.mapper.UserMapper;
import com.fitness.user.internal.repository.TrainerSpecializationRepository;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The specialisation half of "an administrator manages the reference data" (docs/13 §13.1).
 *
 * <p>It lives in {@code user} rather than in {@code admin} for the same reason the exercise
 * catalogue's administration lives in {@code exercise}: docs/20 §20.3 rule 1 says a module owns its
 * own tables, and {@code admin} sits above this one. What {@code admin} owns is the audit entry,
 * and its interceptor writes one for every request that reaches here.
 *
 * <p>Nothing is ever deleted. A specialisation somebody selected two years ago still has to render
 * on their profile, so it is deactivated and disappears from the choices instead.
 */
@Service
@RequiredArgsConstructor
public class SpecializationAdminService {

    private final TrainerSpecializationRepository specializations;

    @Transactional(readOnly = true)
    public Page<SpecializationView> list(Pageable pageable) {
        return specializations.findAllByOrderBySortOrderAscIdAsc(pageable)
                .map(UserMapper::toSpecializationView);
    }

    @Transactional(readOnly = true)
    public SpecializationView get(UUID id) {
        return UserMapper.toSpecializationView(require(id));
    }

    @Transactional
    public SpecializationView create(SpecializationCommand command) {
        String code = normalize(command.code());
        if (specializations.existsByCode(code)) {
            throw new ConflictException(
                    ErrorCode.DATA_CONFLICT, "A specialization with this code already exists");
        }
        TrainerSpecialization created = new TrainerSpecialization(
                UUID.randomUUID(), code, command.name(), command.sortOrder());
        created.revise(command.name(), command.sortOrder(), command.active());
        return UserMapper.toSpecializationView(specializations.save(created));
    }

    @Transactional
    public SpecializationView update(UUID id, SpecializationCommand command) {
        TrainerSpecialization specialization = require(id);
        if (!specialization.code().equalsIgnoreCase(command.code())) {
            throw new BadRequestException(
                    ErrorCode.VALIDATION_FAILED, "Specialization codes are immutable");
        }
        specialization.revise(command.name(), command.sortOrder(), command.active());
        return UserMapper.toSpecializationView(specialization);
    }

    @Transactional
    public SpecializationView deactivate(UUID id) {
        TrainerSpecialization specialization = require(id);
        specialization.revise(specialization.name(), specialization.sortOrder(), false);
        return UserMapper.toSpecializationView(specialization);
    }

    private TrainerSpecialization require(UUID id) {
        return specializations.findById(id).orElseThrow(() -> new NotFoundException(
                ErrorCode.SPECIALIZATION_NOT_FOUND, "Specialization was not found"));
    }

    private static String normalize(String code) {
        return code.strip().toUpperCase(Locale.ROOT);
    }
}
