package com.fitness.workout.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fitness.exercise.api.MeasurementType;
import com.fitness.plan.api.BlockType;
import com.fitness.plan.api.PlanBlockSnapshot;
import com.fitness.plan.api.PlanDaySnapshot;
import com.fitness.plan.api.PlanExerciseSnapshot;
import com.fitness.plan.api.PlanFacade;
import com.fitness.plan.api.PlanSetSnapshot;
import com.fitness.plan.api.PlanStepSnapshot;
import com.fitness.plan.api.SetPurpose;
import com.fitness.plan.api.SetTechnique;
import com.fitness.workout.api.WorkoutStatus;
import com.fitness.workout.internal.domain.ExerciseIdentity;
import com.fitness.workout.internal.domain.RecordedBlock;
import com.fitness.workout.internal.domain.RecordedExercise;
import com.fitness.workout.internal.domain.RecordedSession;
import com.fitness.workout.internal.domain.RecordedSet;
import com.fitness.workout.internal.domain.RecordedStep;
import com.fitness.workout.internal.domain.WorkoutSession;
import com.fitness.workout.internal.repository.WorkoutStore;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** docs/07 §7.8: the write path, and the one place where a race costs somebody their history. */
class WorkoutIngestionServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-02T18:00:00Z");
    private static final ZoneId KYIV = ZoneId.of("Europe/Kyiv");
    private static final UUID USER = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID STRANGER = UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");
    private static final UUID WORKOUT = UUID.fromString("cccccccc-cccc-4ccc-8ccc-cccccccccccc");
    private static final UUID PLAN = UUID.fromString("dddddddd-dddd-4ddd-8ddd-dddddddddddd");
    private static final UUID PLAN_DAY = UUID.fromString("eeeeeeee-eeee-4eee-8eee-eeeeeeeeeeee");
    private static final UUID BENCH_PRESS = UUID.fromString("11111111-1111-4111-8111-111111111111");

    private final WorkoutStore store = mock(WorkoutStore.class);
    private final WorkoutCatalogue catalogue = mock(WorkoutCatalogue.class);
    private final PersonalRecordService personalRecords = mock(PersonalRecordService.class);
    private final PlanFacade plans = mock(PlanFacade.class);

    private WorkoutIngestionService ingestion;

    @BeforeEach
    void setUp() {
        ingestion = new WorkoutIngestionService(
                store, catalogue, personalRecords, plans, Clock.fixed(NOW, ZoneId.of("UTC")));
        when(personalRecords.applyFrom(any())).thenReturn(List.of());
        when(store.findForUpdate(any())).thenReturn(Optional.empty());
        when(store.findInProgressId(any())).thenReturn(Optional.empty());
        when(store.loadTree(any())).thenReturn(Optional.empty());
        when(store.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(catalogue.resolver(any(), any())).thenReturn(
                exerciseId -> new ExerciseIdentity("Bench press", MeasurementType.WEIGHT_REPS));
    }

    @Test
    void startingFromAPlanDayCopiesTheStructureCompletely() {
        when(plans.getDaySnapshot(PLAN_DAY, USER)).thenReturn(Optional.of(snapshot()));

        IngestionOutcome outcome = ingestion.start(USER, new StartSessionCommand(
                WORKOUT, PLAN_DAY, null, NOW.minus(Duration.ofMinutes(30)), KYIV));

        assertThat(outcome).isInstanceOf(IngestionOutcome.Created.class);
        WorkoutViews.Session session = ((IngestionOutcome.Created) outcome).session();
        assertThat(session.planId()).isEqualTo(PLAN);
        assertThat(session.planDayId()).isEqualTo(PLAN_DAY);
        assertThat(session.dayName()).isEqualTo("Day A");
        assertThat(session.blocks()).hasSize(1);
        WorkoutViews.Exercise exercise = session.blocks().getFirst().exercises().getFirst();
        // The name and the measurement type are copies taken from the snapshot, not lookups.
        assertThat(exercise.exerciseName()).isEqualTo("Bench press");
        assertThat(exercise.measurementType()).isEqualTo(MeasurementType.WEIGHT_REPS);
        // Three planned sets, none of them performed yet: the steps are the fact.
        assertThat(exercise.sets()).hasSize(3);
        assertThat(exercise.sets()).allSatisfy(set -> {
            assertThat(set.performed()).isFalse();
            assertThat(set.plannedWeightKg()).isEqualByComparingTo("80.00");
            assertThat(set.plannedReps()).isEqualTo(10);
        });
    }

    @Test
    void aFreeSessionNeedsNoPlanAtAll() {
        IngestionOutcome outcome = ingestion.start(USER, new StartSessionCommand(
                WORKOUT, null, "Whatever I feel like", NOW, KYIV));

        assertThat(outcome).isInstanceOf(IngestionOutcome.Created.class);
        WorkoutViews.Session session = ((IngestionOutcome.Created) outcome).session();
        assertThat(session.planId()).isNull();
        assertThat(session.planDayId()).isNull();
        assertThat(session.dayName()).isEqualTo("Whatever I feel like");
        verify(plans, never()).getDaySnapshot(any(), any());
    }

    @Test
    void submittingTheSameSessionTwiceWritesItOnce() {
        SubmitSessionCommand command = submission();

        IngestionOutcome first = ingestion.submit(USER, command);
        assertThat(first).isInstanceOf(IngestionOutcome.Created.class);

        WorkoutSession stored = storedSession(WorkoutStatus.IN_PROGRESS);
        when(store.findForUpdate(WORKOUT)).thenReturn(Optional.of(stored));

        IngestionOutcome second = ingestion.submit(USER, command);
        assertThat(second).isInstanceOf(IngestionOutcome.Updated.class);
        // One create, one update: never a second row.
        verify(store).save(any());
    }

    @Test
    void resubmittingASessionThatIsOverReturnsTheStoredVersionUnmodified() {
        WorkoutSession finished = storedSession(WorkoutStatus.IN_PROGRESS);
        finished.finish(NOW, NOW);
        BigDecimal recordedTonnage = finished.getTotalTonnageKg();
        when(store.findForUpdate(WORKOUT)).thenReturn(Optional.of(finished));

        IngestionOutcome outcome = ingestion.submit(USER, submission());

        assertThat(outcome).isInstanceOf(IngestionOutcome.AlreadyRecorded.class);
        IngestionOutcome.AlreadyRecorded recorded = (IngestionOutcome.AlreadyRecorded) outcome;
        assertThat(recorded.submissionDiffered()).isTrue();
        assertThat(recorded.session().status()).isEqualTo(WorkoutStatus.COMPLETED);
        assertThat(finished.getTotalTonnageKg()).isEqualByComparingTo(recordedTonnage);
    }

    @Test
    void anAbandonedSessionSubmittedAfterwardsIsNotModified() {
        WorkoutSession abandoned = storedSession(WorkoutStatus.IN_PROGRESS);
        abandoned.abandon(NOW.plus(Duration.ofHours(13)));
        when(store.findForUpdate(WORKOUT)).thenReturn(Optional.of(abandoned));

        IngestionOutcome outcome = ingestion.submit(USER, submission());

        assertThat(outcome).isInstanceOf(IngestionOutcome.AlreadyRecorded.class);
        assertThat(abandoned.getStatus()).isEqualTo(WorkoutStatus.ABANDONED);
        assertThat(abandoned.blocks()).hasSize(1);
    }

    @Test
    void somebodyElsesSessionIdentifierLooksLikeNothingAtAll() {
        WorkoutSession theirs = storedSession(WorkoutStatus.IN_PROGRESS);
        when(store.findForUpdate(WORKOUT)).thenReturn(Optional.of(theirs));

        IngestionOutcome outcome = ingestion.submit(STRANGER, submission());

        assertThat(outcome).isEqualTo(IngestionOutcome.Rejected.of(
                IngestionOutcome.Reason.NOT_YOURS, "The session was not found"));
        assertThat(WorkoutRejections.toException((IngestionOutcome.Rejected) outcome))
                .isInstanceOf(com.fitness.shared.error.NotFoundException.class);
    }

    @Test
    void aSecondSessionCannotStartWhileOneIsRunningAndTheRefusalCarriesItsIdentifier() {
        UUID running = UUID.randomUUID();
        when(store.findInProgressId(USER)).thenReturn(Optional.of(running));

        IngestionOutcome outcome = ingestion.start(USER, new StartSessionCommand(
                WORKOUT, null, null, NOW, KYIV));

        assertThat(outcome).isInstanceOf(IngestionOutcome.Rejected.class);
        IngestionOutcome.Rejected rejected = (IngestionOutcome.Rejected) outcome;
        assertThat(rejected.reason()).isEqualTo(IngestionOutcome.Reason.ANOTHER_SESSION_IN_PROGRESS);
        assertThat(rejected.conflictingSessionId()).isEqualTo(running);
        assertThat(WorkoutRejections.toException(rejected))
                .hasMessageContaining(running.toString());
    }

    @Test
    void resumingTheSessionAlreadyRunningIsNotAConflictWithItself() {
        WorkoutSession running = storedSession(WorkoutStatus.IN_PROGRESS);
        when(store.findForUpdate(WORKOUT)).thenReturn(Optional.of(running));
        when(store.findInProgressId(USER)).thenReturn(Optional.of(WORKOUT));

        IngestionOutcome outcome = ingestion.start(USER, new StartSessionCommand(
                WORKOUT, null, null, NOW, KYIV));

        assertThat(outcome).isInstanceOf(IngestionOutcome.Updated.class);
    }

    @Test
    void aStartTimeInTheFutureOrTooFarInThePastIsRefused() {
        IngestionOutcome future = ingestion.start(USER, new StartSessionCommand(
                WORKOUT, null, null, NOW.plus(Duration.ofHours(2)), KYIV));
        assertThat(((IngestionOutcome.Rejected) future).reason())
                .isEqualTo(IngestionOutcome.Reason.START_IN_FUTURE);

        IngestionOutcome ancient = ingestion.start(USER, new StartSessionCommand(
                WORKOUT, null, null, NOW.minus(Duration.ofDays(8)), KYIV));
        assertThat(((IngestionOutcome.Rejected) ancient).reason())
                .isEqualTo(IngestionOutcome.Reason.START_TOO_OLD);

        // Hours old is entirely normal: the session happened offline.
        IngestionOutcome offline = ingestion.start(USER, new StartSessionCommand(
                WORKOUT, null, null, NOW.minus(Duration.ofHours(6)), KYIV));
        assertThat(offline).isInstanceOf(IngestionOutcome.Created.class);
    }

    @Test
    void anUnknownTrainingDayIsReportedAsSuch() {
        when(plans.getDaySnapshot(PLAN_DAY, USER)).thenReturn(Optional.empty());

        IngestionOutcome outcome = ingestion.start(USER, new StartSessionCommand(
                WORKOUT, PLAN_DAY, null, NOW, KYIV));

        assertThat(((IngestionOutcome.Rejected) outcome).reason())
                .isEqualTo(IngestionOutcome.Reason.PLAN_DAY_UNAVAILABLE);
    }

    @Test
    void finishingTwiceIsIdempotent() {
        WorkoutSession session = storedSession(WorkoutStatus.IN_PROGRESS);
        when(store.findForUpdate(WORKOUT)).thenReturn(Optional.of(session));

        assertThat(ingestion.finish(USER, WORKOUT, NOW)).isInstanceOf(IngestionOutcome.Updated.class);
        assertThat(ingestion.finish(USER, WORKOUT, NOW.plus(Duration.ofHours(1))))
                .isInstanceOf(IngestionOutcome.AlreadyRecorded.class);
        assertThat(session.getFinishedAt()).isEqualTo(NOW);
    }

    private SubmitSessionCommand submission() {
        return new SubmitSessionCommand(
                WORKOUT, null, NOW.minus(Duration.ofHours(1)), KYIV, recordedContent());
    }

    private static RecordedSession recordedContent() {
        return new RecordedSession("Day A", null, List.of(new RecordedBlock(
                BlockType.SINGLE, 1, 120, List.of(new RecordedExercise(
                        BENCH_PRESS, null, false, List.of(new RecordedSet(
                                1, SetPurpose.WORKING, SetTechnique.NORMAL, false, false, false,
                                null, NOW, null, null, null,
                                List.of(new RecordedStep(new BigDecimal("80.00"), 10, null, null)))))))));
    }

    private WorkoutSession storedSession(WorkoutStatus expected) {
        WorkoutSession session = WorkoutSession.startFree(
                WORKOUT, USER, "Day A", NOW.minus(Duration.ofHours(1)), KYIV, NOW);
        session.replaceContents(
                recordedContent(),
                exerciseId -> new ExerciseIdentity("Bench press", MeasurementType.WEIGHT_REPS),
                UUID::randomUUID,
                NOW);
        assertThat(session.getStatus()).isEqualTo(expected);
        return session;
    }

    private static PlanDaySnapshot snapshot() {
        PlanStepSnapshot step = new PlanStepSnapshot(0, new BigDecimal("80.00"), 8, 10, null, null);
        List<PlanSetSnapshot> sets = List.of(
                new PlanSetSnapshot(0, SetPurpose.WORKING, SetTechnique.NORMAL, false, false, false,
                        List.of(step)),
                new PlanSetSnapshot(1, SetPurpose.WORKING, SetTechnique.NORMAL, false, false, false,
                        List.of(step)),
                new PlanSetSnapshot(2, SetPurpose.WORKING, SetTechnique.NORMAL, false, false, false,
                        List.of(step)));
        PlanExerciseSnapshot exercise = new PlanExerciseSnapshot(
                UUID.randomUUID(), BENCH_PRESS, "Bench press", MeasurementType.WEIGHT_REPS, 0,
                8, 10, new BigDecimal("80.00"), null, null, null, null, 120, false, null,
                List.of(), sets);
        PlanBlockSnapshot block = new PlanBlockSnapshot(
                UUID.randomUUID(), BlockType.SINGLE, 0, 3, 120, 0, null, List.of(exercise));
        return new PlanDaySnapshot(
                PLAN, PLAN_DAY, USER, "Upper body", "Day A", 0, null, List.of(block));
    }

    @SuppressWarnings("unused")
    private static Map<UUID, ExerciseIdentity> unusedIdentities() {
        return Map.of();
    }
}
