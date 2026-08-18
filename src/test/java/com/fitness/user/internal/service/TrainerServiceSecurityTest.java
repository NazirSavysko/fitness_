package com.fitness.user.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fitness.auth.api.ApplicationRole;
import com.fitness.auth.api.CurrentUser;
import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.ForbiddenException;
import com.fitness.shared.error.NotFoundException;
import com.fitness.user.api.UserFacade;
import com.fitness.user.internal.repository.TrainerProfileRepository;
import com.fitness.user.internal.repository.TrainerSpecializationRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TrainerServiceSecurityTest {

    private final UUID userId = UUID.randomUUID();
    private CurrentUserProvider currentUserProvider;
    private UserProvisioningService provisioningService;
    private TrainerProfileRepository trainerRepository;
    private TrainerSpecializationRepository specializationRepository;
    private UserFacade userFacade;
    private TrainerService service;

    @BeforeEach
    void setUp() {
        currentUserProvider = mock(CurrentUserProvider.class);
        provisioningService = mock(UserProvisioningService.class);
        trainerRepository = mock(TrainerProfileRepository.class);
        specializationRepository = mock(TrainerSpecializationRepository.class);
        userFacade = mock(UserFacade.class);
        service = new TrainerService(
                currentUserProvider,
                provisioningService,
                trainerRepository,
                specializationRepository,
                mock(com.fitness.user.internal.repository.UserProfileRepository.class),
                userFacade,
                Clock.fixed(Instant.parse("2026-08-14T12:00:00Z"), ZoneOffset.UTC)
        );
    }

    @Test
    void trainerMutationRejectsUnverifiedEmailBeforeAnyWrite() {
        when(currentUserProvider.requireCurrentUser()).thenReturn(currentUser(
                false, Set.of(ApplicationRole.USER, ApplicationRole.TRAINER)));

        ForbiddenException exception = catchThrowableOfType(
                () -> service.createCurrentTrainerProfile(emptyCreateCommand()),
                ForbiddenException.class
        );

        assertThat(exception.code()).isEqualTo(ErrorCode.EMAIL_NOT_VERIFIED);
        verifyNoInteractions(provisioningService, trainerRepository, specializationRepository);
    }

    @Test
    void trainerMutationRejectsVerifiedAccountWithoutTrainerRole() {
        when(currentUserProvider.requireCurrentUser()).thenReturn(currentUser(
                true, Set.of(ApplicationRole.USER)));

        ForbiddenException exception = catchThrowableOfType(
                () -> service.createCurrentTrainerProfile(emptyCreateCommand()),
                ForbiddenException.class
        );

        assertThat(exception.code()).isEqualTo(ErrorCode.TRAINER_ROLE_REQUIRED);
        verifyNoInteractions(provisioningService, trainerRepository, specializationRepository);
    }

    @Test
    void publicTrainerAndSpecializationReadsAlsoRequireVerifiedEmail() {
        when(currentUserProvider.requireCurrentUser()).thenReturn(currentUser(
                false, Set.of(ApplicationRole.USER)));

        ForbiddenException trainerError = catchThrowableOfType(
                () -> service.getPublicTrainerProfile(UUID.randomUUID()),
                ForbiddenException.class
        );
        ForbiddenException catalogError = catchThrowableOfType(
                service::listSpecializations,
                ForbiddenException.class
        );

        assertThat(trainerError.code()).isEqualTo(ErrorCode.EMAIL_NOT_VERIFIED);
        assertThat(catalogError.code()).isEqualTo(ErrorCode.EMAIL_NOT_VERIFIED);
        verifyNoInteractions(userFacade, specializationRepository);
    }

    @Test
    void verifiedUserMayReadOwnTrainerProfileWithoutCurrentTrainerRole() {
        when(currentUserProvider.requireCurrentUser()).thenReturn(currentUser(
                true, Set.of(ApplicationRole.USER)));
        when(trainerRepository.findById(userId)).thenReturn(java.util.Optional.empty());

        NotFoundException exception = catchThrowableOfType(
                service::getCurrentTrainerProfile,
                NotFoundException.class
        );

        assertThat(exception.code()).isEqualTo(ErrorCode.TRAINER_PROFILE_NOT_FOUND);
    }

    private CurrentUser currentUser(boolean emailVerified, Set<ApplicationRole> roles) {
        return new CurrentUser(userId, "user@example.test", emailVerified, roles);
    }

    private static CreateTrainerProfileCommand emptyCreateCommand() {
        return new CreateTrainerProfileCommand(null, null, null, false, List.of(), List.of());
    }
}
