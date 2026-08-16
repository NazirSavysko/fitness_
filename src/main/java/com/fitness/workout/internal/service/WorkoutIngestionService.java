package com.fitness.workout.internal.service;

import com.fitness.plan.api.PlanDaySnapshot;
import com.fitness.plan.api.PlanFacade;
import com.fitness.workout.internal.domain.ExerciseIdentity;
import com.fitness.workout.internal.domain.RecordedSession;
import com.fitness.workout.internal.domain.WorkoutSession;
import com.fitness.workout.internal.mapper.WorkoutMapper;
import com.fitness.workout.internal.repository.WorkoutStore;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The write path, and the one place where a race costs somebody their training history.
 *
 * <p>Everything here runs in one transaction and starts by taking a row lock on the session, so ten
 * phones surfacing from the underground at the same moment queue up instead of colliding. The first
 * of them creates the session; the rest find it and update it. Resubmission is safe by
 * construction, not by luck.
 *
 * <p>A session that is over is never touched again (docs/31 item 41). Its stored version is handed
 * back and the divergence, if any, is logged — docs/07 §7.8 is explicit that the server's copy
 * wins once a session has been put away.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WorkoutIngestionService {

    private final WorkoutStore store;
    private final WorkoutCatalogue catalogue;
    private final PersonalRecordService personalRecords;
    private final PlanFacade plans;
    private final Clock clock;

    @Transactional
    public IngestionOutcome start(UUID userId, StartSessionCommand command) {
        Instant now = clock.instant();
        Optional<IngestionOutcome.Rejected> invalidStart =
                SessionStartTimes.validate(command.startedAt(), now);
        if (invalidStart.isPresent()) {
            return invalidStart.get();
        }

        Optional<WorkoutSession> existing = store.findForUpdate(command.workoutId());
        if (existing.isPresent()) {
            // Starting twice with the same identifier is the same start, retried.
            WorkoutSession session = existing.get();
            if (!session.ownedBy(userId)) {
                return notYours();
            }
            return session.getStatus().open()
                    ? new IngestionOutcome.Updated(view(session))
                    : new IngestionOutcome.AlreadyRecorded(view(session), false);
        }

        Optional<IngestionOutcome.Rejected> blocked = rejectIfAnotherSessionIsRunning(userId, command.workoutId());
        if (blocked.isPresent()) {
            return blocked.get();
        }

        if (command.planDayId() == null) {
            WorkoutSession free = WorkoutSession.startFree(
                    command.workoutId(), userId, freeSessionName(command.dayName()),
                    command.startedAt(), command.timezone(), now);
            return new IngestionOutcome.Created(view(store.save(free)));
        }

        PlanDaySnapshot snapshot = plans.getDaySnapshot(command.planDayId(), userId).orElse(null);
        if (snapshot == null) {
            return IngestionOutcome.Rejected.of(
                    IngestionOutcome.Reason.PLAN_DAY_UNAVAILABLE, "The training day was not found");
        }
        WorkoutSession session = WorkoutSession.startFromPlan(
                command.workoutId(), userId, snapshot.planId(), snapshot.planDayId(),
                snapshot.dayName(), command.startedAt(), command.timezone(), now);
        RecordedSession copied = PlanSnapshotCopier.toRecordedSession(snapshot);
        ExerciseIdentity.Resolver identities = fixedResolver(PlanSnapshotCopier.identities(snapshot));
        WorkoutErrors.run(() -> session.replaceContents(copied, identities, UUID::randomUUID, now));
        return new IngestionOutcome.Created(view(store.save(session)));
    }

    /**
     * The full upsert of docs/07 §7.8. The submission carries the whole tree, so a session that the
     * server has never seen can be created from it outright.
     */
    @Transactional
    public IngestionOutcome submit(UUID userId, SubmitSessionCommand command) {
        Instant now = clock.instant();
        Optional<IngestionOutcome.Rejected> invalidStart =
                SessionStartTimes.validate(command.startedAt(), now);
        if (invalidStart.isPresent()) {
            return invalidStart.get();
        }

        Optional<WorkoutSession> existing = store.findForUpdate(command.workoutId());
        if (existing.isEmpty()) {
            Optional<IngestionOutcome.Rejected> blocked =
                    rejectIfAnotherSessionIsRunning(userId, command.workoutId());
            if (blocked.isPresent()) {
                return blocked.get();
            }
            return new IngestionOutcome.Created(view(createFromSubmission(userId, command, now)));
        }

        WorkoutSession session = existing.get();
        if (!session.ownedBy(userId)) {
            return notYours();
        }
        if (!session.getStatus().open()) {
            boolean differed = !command.content().blocks().isEmpty();
            if (differed) {
                log.info("Session {} was resubmitted after it had already been recorded as {}; "
                        + "the stored version is kept", session.getId(), session.getStatus());
            }
            return new IngestionOutcome.AlreadyRecorded(view(session), differed);
        }

        applyContent(session, command.content(), now);
        return new IngestionOutcome.Updated(view(session));
    }

    @Transactional
    public IngestionOutcome finish(UUID userId, UUID workoutId, Instant finishedAt) {
        WorkoutSession session = store.findForUpdate(workoutId).orElse(null);
        if (session == null || !session.ownedBy(userId)) {
            return notYours();
        }
        if (!session.getStatus().open()) {
            return new IngestionOutcome.AlreadyRecorded(view(session), false);
        }
        Instant now = clock.instant();
        WorkoutErrors.run(() -> session.finish(finishedAt, now));
        // docs/08 §8.6: computed once, here, and stored. Records fall out of the same pass.
        return new IngestionOutcome.Updated(view(session), personalRecords.applyFrom(session));
    }

    @Transactional
    public IngestionOutcome cancel(UUID userId, UUID workoutId) {
        WorkoutSession session = store.findForUpdate(workoutId).orElse(null);
        if (session == null || !session.ownedBy(userId)) {
            return notYours();
        }
        if (!session.getStatus().open()) {
            return new IngestionOutcome.AlreadyRecorded(view(session), false);
        }
        WorkoutErrors.run(() -> session.cancel(clock.instant()));
        return new IngestionOutcome.Updated(view(session));
    }

    /**
     * The view is built here, inside the transaction that produced it, so nothing has to be read
     * from a detached entity once that transaction has closed.
     */
    private WorkoutViews.Session view(WorkoutSession session) {
        store.flush();
        return WorkoutMapper.toSession(store.loadTree(session.getId()).orElse(session));
    }

    private WorkoutSession createFromSubmission(UUID userId, SubmitSessionCommand command, Instant now) {
        String dayName = command.content().dayName() == null
                ? freeSessionName(null)
                : command.content().dayName();
        UUID planId = command.planDayId() == null
                ? null
                : plans.getDaySnapshot(command.planDayId(), userId).map(PlanDaySnapshot::planId).orElse(null);
        WorkoutSession session = planId == null
                ? WorkoutSession.startFree(
                        command.workoutId(), userId, dayName, command.startedAt(), command.timezone(), now)
                : WorkoutSession.startFromPlan(
                        command.workoutId(), userId, planId, command.planDayId(), dayName,
                        command.startedAt(), command.timezone(), now);
        applyContent(session, command.content(), now);
        return store.save(session);
    }

    private void applyContent(WorkoutSession session, RecordedSession content, Instant now) {
        ExerciseIdentity.Resolver identities =
                catalogue.resolver(content.exerciseIds(), session.frozenIdentities());
        WorkoutErrors.run(() -> session.replaceContents(content, identities, UUID::randomUUID, now));
    }

    /**
     * docs/07 §7.2: only one session may be running. The refusal carries the identifier of the one
     * already going, so the client can offer to resume it instead of losing it.
     */
    private Optional<IngestionOutcome.Rejected> rejectIfAnotherSessionIsRunning(UUID userId, UUID workoutId) {
        return store.findInProgressId(userId)
                .filter(runningId -> !runningId.equals(workoutId))
                .map(runningId -> new IngestionOutcome.Rejected(
                        IngestionOutcome.Reason.ANOTHER_SESSION_IN_PROGRESS,
                        "A session is already in progress", runningId));
    }

    private static ExerciseIdentity.Resolver fixedResolver(Map<UUID, ExerciseIdentity> identities) {
        return exerciseId -> {
            ExerciseIdentity identity = identities.get(exerciseId);
            if (identity == null) {
                throw new IllegalStateException("The plan snapshot did not name exercise " + exerciseId);
            }
            return identity;
        };
    }

    private static IngestionOutcome.Rejected notYours() {
        return IngestionOutcome.Rejected.of(
                IngestionOutcome.Reason.NOT_YOURS, "The session was not found");
    }

    private static String freeSessionName(@org.jspecify.annotations.Nullable String requested) {
        return requested == null || requested.isBlank() ? "Free session" : requested.trim();
    }
}
