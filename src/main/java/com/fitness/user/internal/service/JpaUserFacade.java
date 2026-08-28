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
import com.fitness.user.internal.repository.UserSettingsRepository;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class JpaUserFacade implements UserFacade {

    private static final int MAXIMUM_BATCH_SIZE = 500;

    private final UserProfileRepository profileRepository;
    private final TrainerProfileRepository trainerRepository;
    private final UserSettingsRepository settingsRepository;

    public JpaUserFacade(
            UserProfileRepository profileRepository,
            TrainerProfileRepository trainerRepository,
            UserSettingsRepository settingsRepository
    ) {
        this.profileRepository = profileRepository;
        this.trainerRepository = trainerRepository;
        this.settingsRepository = settingsRepository;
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

    @Override
    @Transactional(readOnly = true)
    public Optional<String> preferredLanguage(UUID userId) {
        Objects.requireNonNull(userId, "userId");
        return settingsRepository.findById(userId).map(settings -> settings.language());
    }

    @Override
    @Transactional(readOnly = true)
    public List<UUID> findIdsByNameContaining(String fragment, int limit) {
        String trimmed = Objects.requireNonNull(fragment, "fragment").strip();
        if (trimmed.isEmpty()) {
            return List.of();
        }
        return profileRepository.findIdsByNameFragment(
                likePattern(trimmed), PageRequest.ofSize(Math.clamp(limit, 1, MAXIMUM_BATCH_SIZE)));
    }

    /**
     * A contains-match on what somebody typed, with the wildcards escaped.
     *
     * <p>Unescaped, a search for {@code %} matches every profile in the database — which then comes
     * back to the administration list as "every account matched by name". A person typing a per-cent
     * sign means a per-cent sign.
     */
    static String likePattern(String fragment) {
        String escaped = fragment.toLowerCase(Locale.ROOT)
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");
        return "%" + escaped + "%";
    }

    private UserProfile requireProfile(UUID userId) {
        return profileRepository.findById(userId).orElseThrow(() -> new NotFoundException(
                ErrorCode.USER_PROFILE_NOT_FOUND,
                "User profile was not found"
        ));
    }
}
