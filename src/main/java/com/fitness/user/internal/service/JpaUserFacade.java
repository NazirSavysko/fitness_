package com.fitness.user.internal.service;

import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.NotFoundException;
import com.fitness.user.api.TrainerPublicProfile;
import com.fitness.user.api.UserFacade;
import com.fitness.user.api.UserSummary;
import com.fitness.user.internal.domain.TrainerProfile;
import com.fitness.user.internal.domain.UserProfile;
import com.fitness.user.internal.mapper.UserMapper;
import com.fitness.user.internal.repository.TrainerProfileRepository;
import com.fitness.user.internal.repository.UserProfileRepository;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class JpaUserFacade implements UserFacade {

    private static final int MAXIMUM_BATCH_SIZE = 500;

    private final UserProfileRepository profileRepository;
    private final TrainerProfileRepository trainerRepository;

    public JpaUserFacade(
            UserProfileRepository profileRepository,
            TrainerProfileRepository trainerRepository
    ) {
        this.profileRepository = profileRepository;
        this.trainerRepository = trainerRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public UserSummary requireUser(UUID userId) {
        return UserMapper.toUserSummary(requireProfile(userId));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, UserSummary> findUsers(Set<UUID> userIds) {
        Objects.requireNonNull(userIds, "userIds");
        if (userIds.size() > MAXIMUM_BATCH_SIZE) {
            throw UserRules.validation(
                    "A user summary batch may contain at most " + MAXIMUM_BATCH_SIZE + " ids");
        }
        if (userIds.isEmpty()) {
            return Map.of();
        }

        Map<UUID, UserProfile> found = new HashMap<>();
        profileRepository.findAllById(userIds).forEach(profile -> found.put(profile.id(), profile));
        Map<UUID, UserSummary> ordered = new LinkedHashMap<>();
        for (UUID userId : userIds) {
            UserProfile profile = found.get(userId);
            if (profile != null) {
                ordered.put(userId, UserMapper.toUserSummary(profile));
            }
        }
        return Collections.unmodifiableMap(ordered);
    }

    @Override
    @Transactional(readOnly = true)
    public TrainerPublicProfile requirePublicTrainer(UUID trainerUserId) {
        UserProfile profile = requireProfile(trainerUserId);
        TrainerProfile trainer = trainerRepository.findById(trainerUserId).orElseThrow(() ->
                new NotFoundException(
                        ErrorCode.TRAINER_PROFILE_NOT_FOUND,
                        "Trainer profile was not found"
                ));
        return UserMapper.toPublicTrainer(profile, trainer);
    }

    private UserProfile requireProfile(UUID userId) {
        return profileRepository.findById(userId).orElseThrow(() -> new NotFoundException(
                ErrorCode.USER_PROFILE_NOT_FOUND,
                "User profile was not found"
        ));
    }
}
