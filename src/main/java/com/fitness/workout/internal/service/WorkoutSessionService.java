package com.fitness.workout.internal.service;

import com.fitness.auth.api.CurrentUser;
import com.fitness.workout.api.WorkoutStatus;
import com.fitness.workout.api.WorkoutSummary;
import com.fitness.workout.internal.domain.WorkoutSession;
import com.fitness.workout.internal.mapper.WorkoutMapper;
import com.fitness.workout.internal.repository.WorkoutStore;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The entry point for everything a client does with a session.
 *
 * <p>Writes are delegated to {@link WorkoutIngestionService}, which owns the transaction, and
 * retried here exactly once. The retry has to live outside that transaction: when two submissions
 * of a brand-new session race, one of them loses on the primary key and its transaction is already
 * rolled back by the time we hear about it. The second attempt finds the row the winner inserted
 * and updates it, so ten concurrent submissions still produce one session and no error.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WorkoutSessionService {

    private final WorkoutIngestionService ingestion;
    private final WorkoutStore store;
    private final WorkoutAccessRules access;

    public IngestionOutcome start(StartSessionCommand command) {
        CurrentUser user = access.requireVerifiedUser();
        return retrying(() -> ingestion.start(user.userId(), command));
    }

    public IngestionOutcome submit(SubmitSessionCommand command) {
        CurrentUser user = access.requireVerifiedUser();
        return retrying(() -> ingestion.submit(user.userId(), command));
    }

    public IngestionOutcome finish(UUID workoutId, Instant finishedAt) {
        CurrentUser user = access.requireVerifiedUser();
        return retrying(() -> ingestion.finish(user.userId(), workoutId, finishedAt));
    }

    public IngestionOutcome cancel(UUID workoutId) {
        CurrentUser user = access.requireVerifiedUser();
        return retrying(() -> ingestion.cancel(user.userId(), workoutId));
    }

    /** One session in full. Bounded queries, whatever the number of sets it holds. */
    @Transactional(readOnly = true)
    public WorkoutViews.Session read(UUID workoutId) {
        CurrentUser user = access.requireVerifiedUser();
        WorkoutSession session = store.loadTree(workoutId).orElseThrow(WorkoutErrors::sessionNotFound);
        access.requireReadable(session, user.userId());
        if (!session.getStatus().visible() && !session.ownedBy(user.userId())) {
            throw WorkoutErrors.sessionNotFound();
        }
        return WorkoutMapper.toSession(session);
    }

    /**
     * The history list reads stored session-level values only. Mapping the whole tree here would
     * walk every set and every step of every session on the page — the query that makes a history
     * screen unusable after a year of training (docs/31 item 34).
     */
    @Transactional(readOnly = true)
    public Page<WorkoutSummary> history(
            @Nullable LocalDate from,
            @Nullable LocalDate to,
            @Nullable UUID exerciseId,
            @Nullable WorkoutStatus status,
            Pageable pageable) {
        CurrentUser user = access.requireVerifiedUser();
        return store.listHistory(user.userId(), from, to, exerciseId, status, pageable)
                .map(WorkoutMapper::toSummary);
    }

    /**
     * One week of somebody else's history, for the trainer's client card (docs/09 §9.4 step 3).
     *
     * <p>Reuses the same query and the same summary mapping as {@link #history}; only the subject
     * differs. The access check has already happened — every {@code {clientId}} route passes through
     * the guard {@code coaching} registers before the handler runs.
     *
     * @param weekStart the Monday of the week to open, or {@code null} for the whole history
     */
    @Transactional(readOnly = true)
    public Page<WorkoutSummary> historyOfClient(
            UUID clientId, @Nullable LocalDate weekStart, Pageable pageable) {
        LocalDate from = weekStart;
        LocalDate to = weekStart == null ? null : weekStart.plusDays(6);
        return store.listHistory(clientId, from, to, null, null, pageable)
                .map(WorkoutMapper::toSummary);
    }

    @Transactional(readOnly = true)
    public java.util.Optional<UUID> inProgressSessionId() {
        CurrentUser user = access.requireVerifiedUser();
        return store.findInProgressId(user.userId());
    }

    private IngestionOutcome retrying(Supplier<IngestionOutcome> attempt) {
        try {
            return attempt.get();
        } catch (DataIntegrityViolationException | OptimisticLockingFailureException collision) {
            log.debug("Concurrent submission of the same session, retrying once", collision);
            return attempt.get();
        }
    }
}
