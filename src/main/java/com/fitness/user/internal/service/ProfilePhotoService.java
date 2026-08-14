package com.fitness.user.internal.service;

import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.NotFoundException;
import com.fitness.user.internal.domain.UserProfile;
import com.fitness.user.internal.mapper.UserMapper;
import com.fitness.user.internal.repository.UserProfileRepository;
import com.fitness.user.spi.ProfilePhotoPort;
import java.time.Clock;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProfilePhotoService {

    private final CurrentUserProvider currentUserProvider;
    private final UserProvisioningService provisioningService;
    private final UserProfileRepository profileRepository;
    private final ProfilePhotoPort profilePhotoPort;
    private final Clock clock;

    public ProfilePhotoService(
            CurrentUserProvider currentUserProvider,
            UserProvisioningService provisioningService,
            UserProfileRepository profileRepository,
            ProfilePhotoPort profilePhotoPort,
            Clock clock
    ) {
        this.currentUserProvider = currentUserProvider;
        this.provisioningService = provisioningService;
        this.profileRepository = profileRepository;
        this.profilePhotoPort = profilePhotoPort;
        this.clock = clock;
    }

    @Transactional
    public ProfileView setCurrentPhoto(UUID mediaId, long expectedVersion) {
        Objects.requireNonNull(mediaId, "mediaId");
        UUID userId = currentUserProvider.requireCurrentUser().userId();
        provisioningService.ensureProvisioned(userId);
        UserProfile profile = requireProfile(userId);
        VersionChecks.require(profile.version(), expectedVersion);
        profilePhotoPort.requireUsableProfilePhoto(userId, mediaId);
        profile.changePhoto(mediaId, clock.instant());
        return UserMapper.toProfileView(profileRepository.saveAndFlush(profile));
    }

    @Transactional
    public ProfileView clearCurrentPhoto(long expectedVersion) {
        UUID userId = currentUserProvider.requireCurrentUser().userId();
        provisioningService.ensureProvisioned(userId);
        UserProfile profile = requireProfile(userId);
        VersionChecks.require(profile.version(), expectedVersion);
        profile.changePhoto(null, clock.instant());
        return UserMapper.toProfileView(profileRepository.saveAndFlush(profile));
    }

    private UserProfile requireProfile(UUID userId) {
        return profileRepository.findById(userId).orElseThrow(() -> new NotFoundException(
                ErrorCode.USER_PROFILE_NOT_FOUND,
                "User profile was not found"
        ));
    }
}
