package com.fitness.user.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fitness.auth.api.ApplicationRole;
import com.fitness.auth.api.CurrentUser;
import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.shared.error.BadRequestException;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.PreconditionFailedException;
import com.fitness.user.internal.domain.UserProfile;
import com.fitness.user.internal.repository.UserProfileRepository;
import com.fitness.user.spi.ProfilePhotoPort;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

class ProfilePhotoServiceTest {

    private static final Instant NOW = Instant.parse("2026-08-14T12:00:00Z");

    private final UUID userId = UUID.randomUUID();
    private CurrentUserProvider currentUserProvider;
    private UserProvisioningService provisioningService;
    private UserProfileRepository profileRepository;
    private ProfilePhotoPort photoPort;
    private UserProfile profile;
    private ProfilePhotoService service;

    @BeforeEach
    void setUp() {
        currentUserProvider = mock(CurrentUserProvider.class);
        provisioningService = mock(UserProvisioningService.class);
        profileRepository = mock(UserProfileRepository.class);
        photoPort = mock(ProfilePhotoPort.class);
        profile = new UserProfile(userId, NOW.minusSeconds(60));
        when(currentUserProvider.requireCurrentUser()).thenReturn(new CurrentUser(
                userId, "user@example.test", true, Set.of(ApplicationRole.USER)));
        when(profileRepository.findById(userId)).thenReturn(Optional.of(profile));
        when(profileRepository.saveAndFlush(any(UserProfile.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        service = new ProfilePhotoService(
                currentUserProvider,
                provisioningService,
                profileRepository,
                photoPort,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }

    @Test
    void validatesMediaOwnershipAndStateThroughThePortBeforePersistingTheReference() {
        UUID mediaId = UUID.randomUUID();

        ProfileView result = service.setCurrentPhoto(mediaId, 0L);

        assertThat(result.photoMediaId()).isEqualTo(mediaId);
        InOrder order = inOrder(photoPort, profileRepository);
        order.verify(photoPort).requireUsableProfilePhoto(userId, mediaId);
        order.verify(profileRepository).saveAndFlush(profile);
    }

    @Test
    void rejectedMediaIsNotStored() {
        UUID mediaId = UUID.randomUUID();
        doThrow(new BadRequestException(
                ErrorCode.INVALID_PROFILE_PHOTO, "Media cannot be used as a profile photo"))
                .when(photoPort).requireUsableProfilePhoto(userId, mediaId);

        BadRequestException exception = catchThrowableOfType(
                () -> service.setCurrentPhoto(mediaId, 0L),
                BadRequestException.class
        );

        assertThat(exception.code()).isEqualTo(ErrorCode.INVALID_PROFILE_PHOTO);
        assertThat(profile.photoMediaId()).isNull();
        verify(profileRepository, never()).saveAndFlush(any(UserProfile.class));
    }

    @Test
    void staleIfMatchVersionFailsBeforeCallingMediaOrWriting() {
        PreconditionFailedException exception = catchThrowableOfType(
                () -> service.setCurrentPhoto(UUID.randomUUID(), 1L),
                PreconditionFailedException.class
        );

        assertThat(exception.code()).isEqualTo(ErrorCode.STALE_RESOURCE_VERSION);
        verify(photoPort, never()).requireUsableProfilePhoto(any(), any());
        verify(profileRepository, never()).saveAndFlush(any(UserProfile.class));
    }
}
