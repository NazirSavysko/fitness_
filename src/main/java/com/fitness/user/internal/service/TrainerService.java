package com.fitness.user.internal.service;

import com.fitness.auth.api.ApplicationRole;
import com.fitness.auth.api.CurrentUser;
import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.shared.error.ConflictException;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.ForbiddenException;
import com.fitness.shared.error.NotFoundException;
import com.fitness.user.api.TrainerPublicProfile;
import com.fitness.user.api.UserFacade;
import com.fitness.user.internal.domain.TrainerProfile;
import com.fitness.user.internal.domain.TrainerSpecialization;
import com.fitness.user.internal.domain.UserProfile;
import com.fitness.user.internal.mapper.UserMapper;
import com.fitness.user.internal.repository.TrainerProfileRepository;
import com.fitness.user.internal.repository.TrainerSpecializationRepository;
import com.fitness.user.internal.repository.UserProfileRepository;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TrainerService {

    private static final int MAXIMUM_LINKS = 5;
    private static final int MAXIMUM_SPECIALIZATIONS = 10;

    private final CurrentUserProvider currentUserProvider;
    private final UserProvisioningService provisioningService;
    private final TrainerProfileRepository trainerRepository;
    private final TrainerSpecializationRepository specializationRepository;
    private final UserProfileRepository profileRepository;
    private final UserFacade userFacade;
    private final Clock clock;

    public TrainerService(
            CurrentUserProvider currentUserProvider,
            UserProvisioningService provisioningService,
            TrainerProfileRepository trainerRepository,
            TrainerSpecializationRepository specializationRepository,
            UserProfileRepository profileRepository,
            UserFacade userFacade,
            Clock clock
    ) {
        this.currentUserProvider = currentUserProvider;
        this.provisioningService = provisioningService;
        this.trainerRepository = trainerRepository;
        this.specializationRepository = specializationRepository;
        this.profileRepository = profileRepository;
        this.userFacade = userFacade;
        this.clock = clock;
    }

    @Transactional
    public TrainerProfileView createCurrentTrainerProfile(CreateTrainerProfileCommand command) {
        Objects.requireNonNull(command, "command");
        CurrentUser currentUser = requireVerifiedTrainer();
        UUID userId = currentUser.userId();
        provisioningService.ensureProvisioned(userId);
        if (trainerRepository.existsById(userId)) {
            throw trainerAlreadyExists();
        }

        List<TrainerSpecialization> specializations = resolveSpecializations(command.specializationIds());
        List<TrainerProfile.LinkValue> links = normalizeLinks(command.links());
        TrainerProfile trainer = new TrainerProfile(
                userId,
                UserRules.nullableText(command.about(), 2000, "about"),
                UserRules.experienceYears(command.experienceYears()),
                UserRules.nullableText(command.education(), 2000, "education"),
                command.acceptingClients(),
                clock.instant()
        );
        trainer.replaceSpecializations(specializations);
        trainer.replaceLinks(links);
        return UserMapper.toTrainerProfileView(trainerRepository.saveAndFlush(trainer));
    }

    @Transactional(readOnly = true)
    public TrainerProfileView getCurrentTrainerProfile() {
        CurrentUser currentUser = requireVerifiedUser();
        return UserMapper.toTrainerProfileView(requireTrainer(currentUser.userId()));
    }

    @Transactional
    public TrainerProfileView patchCurrentTrainerProfile(
            TrainerProfilePatch patch,
            long expectedVersion
    ) {
        Objects.requireNonNull(patch, "patch");
        CurrentUser currentUser = requireVerifiedTrainer();
        TrainerProfile trainer = requireTrainer(currentUser.userId());
        VersionChecks.require(trainer.version(), expectedVersion);

        String about = patch.about().present()
                ? UserRules.nullableText(patch.about().value(), 2000, "about")
                : trainer.about();
        Integer experienceYears = patch.experienceYears().present()
                ? UserRules.experienceYears(patch.experienceYears().value())
                : trainer.experienceYears();
        String education = patch.education().present()
                ? UserRules.nullableText(patch.education().value(), 2000, "education")
                : trainer.education();
        boolean acceptingClients = patch.acceptingClients().present()
                ? requirePatchValue(patch.acceptingClients(), "acceptingClients")
                : trainer.acceptingClients();
        List<TrainerSpecialization> specializations = patch.specializationIds().present()
                ? resolveSpecializations(orEmpty(patch.specializationIds().value()))
                : null;
        List<TrainerProfile.LinkValue> links = patch.links().present()
                ? normalizeLinks(orEmpty(patch.links().value()))
                : null;

        trainer.updateDetails(
                about, experienceYears, education, acceptingClients, clock.instant());
        if (specializations != null) {
            trainer.replaceSpecializations(specializations);
        }
        if (links != null) {
            trainer.replaceLinks(links);
        }
        return UserMapper.toTrainerProfileView(trainerRepository.saveAndFlush(trainer));
    }

    @Transactional(readOnly = true)
    public TrainerPublicProfile getPublicTrainerProfile(UUID trainerUserId) {
        requireVerifiedUser();
        return userFacade.requirePublicTrainer(trainerUserId);
    }

    /**
     * The trainer directory (docs/09 §9.1). Without it a client has no way to find anybody to send a
     * request to, so nothing in the coaching flow is reachable.
     *
     * <p>Three queries whatever the page size: the identifiers, then the trainers with their
     * specialisations, then the profiles for the names. Ordering comes from the first query and is
     * preserved through the other two.
     */
    @Transactional(readOnly = true)
    public Page<TrainerDirectoryEntry> searchTrainers(TrainerSearchQuery query, Pageable pageable) {
        requireVerifiedUser();
        Page<UUID> ids = trainerRepository.searchIds(
                query.acceptingClientsOnly(),
                query.namePattern(),
                query.specializationIds().isEmpty() ? null : query.specializationIds(),
                pageable);
        if (ids.isEmpty()) {
            return Page.empty(pageable);
        }
        Map<UUID, TrainerProfile> trainers = trainerRepository
                .findAllWithSpecializations(ids.getContent()).stream()
                .collect(Collectors.toMap(TrainerProfile::userId, trainer -> trainer));
        Map<UUID, UserProfile> profiles = profileRepository.findAllById(ids.getContent()).stream()
                .collect(Collectors.toMap(UserProfile::id, profile -> profile));
        return ids.map(userId -> {
            TrainerProfile trainer = trainers.get(userId);
            UserProfile profile = profiles.get(userId);
            if (trainer == null || profile == null) {
                throw new NotFoundException(
                        ErrorCode.TRAINER_PROFILE_NOT_FOUND, "Trainer profile was not found");
            }
            return UserMapper.toDirectoryEntry(profile, trainer);
        });
    }

    @Transactional(readOnly = true)
    public List<SpecializationView> listSpecializations() {
        requireVerifiedUser();
        return specializationRepository.findByActiveTrueOrderBySortOrderAscIdAsc().stream()
                .map(UserMapper::toSpecializationView)
                .toList();
    }

    private CurrentUser requireVerifiedTrainer() {
        CurrentUser currentUser = requireVerifiedUser();
        if (!currentUser.hasRole(ApplicationRole.TRAINER)) {
            throw new ForbiddenException(
                    ErrorCode.TRAINER_ROLE_REQUIRED,
                    "The TRAINER role is required for this operation"
            );
        }
        return currentUser;
    }

    private CurrentUser requireVerifiedUser() {
        CurrentUser currentUser = currentUserProvider.requireCurrentUser();
        if (!currentUser.emailVerified()) {
            throw new ForbiddenException(
                    ErrorCode.EMAIL_NOT_VERIFIED,
                    "A verified email address is required for this operation"
            );
        }
        return currentUser;
    }

    private TrainerProfile requireTrainer(UUID userId) {
        return trainerRepository.findById(userId).orElseThrow(() -> new NotFoundException(
                ErrorCode.TRAINER_PROFILE_NOT_FOUND,
                "Trainer profile was not found"
        ));
    }

    private List<TrainerSpecialization> resolveSpecializations(List<UUID> suppliedIds) {
        if (suppliedIds.size() > MAXIMUM_SPECIALIZATIONS) {
            throw UserRules.validation("A trainer profile may contain at most 10 specializations");
        }
        LinkedHashSet<UUID> ids = new LinkedHashSet<>();
        for (UUID id : suppliedIds) {
            if (id == null) {
                throw UserRules.validation("specializationIds must not contain null");
            }
            if (!ids.add(id)) {
                throw UserRules.validation("specializationIds must not contain duplicates");
            }
        }
        if (ids.isEmpty()) {
            return List.of();
        }
        List<TrainerSpecialization> resolved = specializationRepository
                .findByIdInAndActiveTrue(ids);
        if (resolved.size() != ids.size()) {
            throw new NotFoundException(
                    ErrorCode.SPECIALIZATION_NOT_FOUND,
                    "One or more active trainer specializations were not found"
            );
        }
        resolved.sort(java.util.Comparator.comparingInt(TrainerSpecialization::sortOrder)
                .thenComparing(TrainerSpecialization::id));
        return resolved;
    }

    private static List<TrainerProfile.LinkValue> normalizeLinks(
            List<TrainerLinkCommand> suppliedLinks
    ) {
        if (suppliedLinks.size() > MAXIMUM_LINKS) {
            throw UserRules.validation("A trainer profile may contain at most 5 links");
        }
        List<TrainerProfile.LinkValue> normalized = new ArrayList<>(suppliedLinks.size());
        Set<String> urls = new HashSet<>();
        for (TrainerLinkCommand suppliedLink : suppliedLinks) {
            if (suppliedLink == null) {
                throw UserRules.validation("links must not contain null");
            }
            TrainerProfile.LinkValue link = UserRules.link(suppliedLink);
            if (!urls.add(link.url())) {
                throw UserRules.validation("links must not contain duplicate URLs");
            }
            normalized.add(link);
        }
        return normalized;
    }

    private static <T> T requirePatchValue(PatchValue<T> patch, String fieldName) {
        T value = patch.value();
        if (value == null) {
            throw UserRules.validation(fieldName + " cannot be cleared");
        }
        return value;
    }

    private static <T> List<T> orEmpty(@Nullable List<T> value) {
        return value == null ? List.of() : value;
    }

    private static ConflictException trainerAlreadyExists() {
        return new ConflictException(
                ErrorCode.TRAINER_PROFILE_ALREADY_EXISTS,
                "A trainer profile already exists for the current user"
        );
    }
}
