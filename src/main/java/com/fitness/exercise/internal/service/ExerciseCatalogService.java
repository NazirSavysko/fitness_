package com.fitness.exercise.internal.service;

import com.fitness.auth.api.CurrentUser;
import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.exercise.api.event.ExerciseDeleted;
import com.fitness.exercise.internal.domain.Exercise;
import com.fitness.exercise.internal.mapper.ExerciseMapper;
import com.fitness.exercise.internal.repository.ExerciseStore;
import com.fitness.exercise.internal.repository.ExerciseSubmissionStore;
import com.fitness.exercise.spi.ExerciseUsageSource;
import com.fitness.shared.error.BadRequestException;
import com.fitness.shared.error.ConflictException;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.NotFoundException;
import java.time.Clock;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ExerciseCatalogService {

    private final CurrentUserProvider currentUsers;
    private final ExerciseStore store;
    private final ExerciseSubmissionStore submissions;
    private final ExerciseMutationSupport mutations;
    private final ExerciseUsage usage;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    @Transactional(readOnly = true)
    public Page<ExerciseListItem> search(ExerciseSearchQuery query, Pageable pageable) {
        CurrentUser user = currentUsers.requireCurrentUser();
        Page<Exercise> page = store.search(user.userId(), query, pageable);
        List<UUID> ids = page.getContent().stream().map(Exercise::getId).toList();
        Set<UUID> favourites = store.favouriteIds(user.userId(), ids);
        return page.map(exercise -> ExerciseMapper.toListItem(
                exercise, query.languageTag(), favourites.contains(exercise.getId())));
    }

    /** Exact reads include hidden common exercises and the requester's own hidden exercises. */
    @Transactional(readOnly = true)
    public ExerciseCardView getCard(UUID exerciseId, String languageTag) {
        CurrentUser user = currentUsers.requireCurrentUser();
        Exercise exercise = store.findVisibleById(exerciseId, user.userId())
                .orElseThrow(ExerciseCatalogService::notFound);
        return mutations.card(exercise, user.userId(), languageTag);
    }

    @Transactional
    public ExerciseCardView createPersonal(CreateExerciseCommand command) {
        CurrentUser user = verifiedUser();
        try {
            Exercise exercise = store.save(mutations.createPersonal(user.userId(), command));
            return mutations.card(exercise, user.userId(), command.baseLanguage());
        } catch (IllegalArgumentException exception) {
            throw invalid(exception);
        }
    }

    @Transactional
    public ExerciseCardView updatePersonal(
            UUID exerciseId,
            UpdateExerciseCommand command,
            long expectedVersion,
            String languageTag
    ) {
        CurrentUser user = verifiedUser();
        Exercise exercise = requireOwned(exerciseId, user.userId());
        ExerciseVersionChecks.require(exercise.version(), expectedVersion);
        try {
            mutations.update(exercise, command, user.userId(), false);
            store.saveAndFlush(exercise);
            return mutations.card(exercise, user.userId(), languageTag);
        } catch (IllegalArgumentException exception) {
            throw invalid(exception);
        }
    }

    @Transactional
    public ExerciseCardView hidePersonal(UUID exerciseId, long expectedVersion, String languageTag) {
        return changeHidden(exerciseId, expectedVersion, true, languageTag);
    }

    @Transactional
    public ExerciseCardView restorePersonal(UUID exerciseId, long expectedVersion, String languageTag) {
        return changeHidden(exerciseId, expectedVersion, false, languageTag);
    }

    @Transactional
    public void deletePersonal(UUID exerciseId, long expectedVersion) {
        CurrentUser user = verifiedUser();
        Exercise exercise = requireOwned(exerciseId, user.userId());
        ExerciseVersionChecks.require(exercise.version(), expectedVersion);
        requirePhysicallyDeletable(exercise);
        store.delete(exercise);
        events.publishEvent(new ExerciseDeleted(UUID.randomUUID(), exerciseId, clock.instant()));
        log.info("Personal exercise {} was physically deleted", exerciseId);
    }

    private ExerciseCardView changeHidden(
            UUID exerciseId,
            long expectedVersion,
            boolean hide,
            String languageTag
    ) {
        CurrentUser user = verifiedUser();
        Exercise exercise = requireOwned(exerciseId, user.userId());
        ExerciseVersionChecks.require(exercise.version(), expectedVersion);
        try {
            if (hide) {
                exercise.hide(clock.instant());
            } else {
                exercise.restore(clock.instant());
            }
        } catch (IllegalStateException exception) {
            throw new ConflictException(ErrorCode.DATA_CONFLICT, exception.getMessage());
        }
        store.saveAndFlush(exercise);
        return mutations.card(exercise, user.userId(), languageTag);
    }

    private Exercise requireOwned(UUID exerciseId, UUID userId) {
        return store.findOwnedById(exerciseId, userId).orElseThrow(ExerciseCatalogService::notFound);
    }

    private CurrentUser verifiedUser() {
        return ExerciseAccessRules.requireVerified(currentUsers.requireCurrentUser());
    }

    private void requirePhysicallyDeletable(Exercise exercise) {
        Set<ExerciseUsageSource> sources = usage.sourcesUsing(exercise.getId());
        boolean referenced = !sources.isEmpty()
                || submissions.hasAny(exercise.getId())
                || store.hasInboundAlternativeReference(exercise.getId());
        try {
            exercise.requireDeletable(referenced);
        } catch (IllegalStateException exception) {
            throw new ConflictException(ErrorCode.EXERCISE_IN_USE,
                    ExerciseUsageReport.refusal(sources));
        }
    }

    private static NotFoundException notFound() {
        return new NotFoundException(ErrorCode.EXERCISE_NOT_FOUND, "Exercise was not found");
    }

    private static BadRequestException invalid(IllegalArgumentException exception) {
        return new BadRequestException(ErrorCode.VALIDATION_FAILED, exception.getMessage());
    }
}
