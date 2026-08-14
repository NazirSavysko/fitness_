package com.fitness.user.internal.service;

import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.NotFoundException;
import com.fitness.user.internal.domain.Gender;
import com.fitness.user.internal.domain.UserProfile;
import com.fitness.user.internal.mapper.UserMapper;
import com.fitness.user.internal.repository.UserProfileRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProfileService {

    private final CurrentUserProvider currentUserProvider;
    private final UserProvisioningService provisioningService;
    private final UserProfileRepository profileRepository;
    private final Clock clock;

    public ProfileService(
            CurrentUserProvider currentUserProvider,
            UserProvisioningService provisioningService,
            UserProfileRepository profileRepository,
            Clock clock
    ) {
        this.currentUserProvider = currentUserProvider;
        this.provisioningService = provisioningService;
        this.profileRepository = profileRepository;
        this.clock = clock;
    }

    @Transactional
    public ProfileView getCurrentProfile() {
        UUID userId = currentUserProvider.requireCurrentUser().userId();
        provisioningService.ensureProvisioned(userId);
        return UserMapper.toProfileView(requireProfile(userId));
    }

    @Transactional
    public ProfileView patchCurrentProfile(ProfilePatch patch, long expectedVersion) {
        Objects.requireNonNull(patch, "patch");
        UUID userId = currentUserProvider.requireCurrentUser().userId();
        provisioningService.ensureProvisioned(userId);
        UserProfile profile = requireProfile(userId);
        VersionChecks.require(profile.version(), expectedVersion);

        String firstName = patch.firstName().present()
                ? UserRules.nullableText(patch.firstName().value(), 100, "firstName")
                : profile.firstName();
        String lastName = patch.lastName().present()
                ? UserRules.nullableText(patch.lastName().value(), 100, "lastName")
                : profile.lastName();
        LocalDate birthDate = patch.birthDate().present()
                ? UserRules.birthDate(patch.birthDate().value(), LocalDate.now(clock))
                : profile.birthDate();
        Gender gender = patch.gender().present()
                ? Objects.requireNonNullElse(patch.gender().value(), Gender.UNSPECIFIED)
                : profile.gender();
        BigDecimal heightCm = patch.heightCm().present()
                ? UserRules.heightCm(patch.heightCm().value())
                : profile.heightCm();

        profile.updateProfile(
                firstName,
                lastName,
                birthDate,
                gender,
                heightCm,
                patch.experienceLevel().present()
                        ? patch.experienceLevel().value() : profile.experienceLevel(),
                patch.goal().present() ? patch.goal().value() : profile.goal(),
                patch.activityLevel().present()
                        ? patch.activityLevel().value() : profile.activityLevel(),
                clock.instant()
        );
        return UserMapper.toProfileView(profileRepository.saveAndFlush(profile));
    }

    private UserProfile requireProfile(UUID userId) {
        return profileRepository.findById(userId).orElseThrow(() -> new NotFoundException(
                ErrorCode.USER_PROFILE_NOT_FOUND,
                "User profile was not found"
        ));
    }
}
