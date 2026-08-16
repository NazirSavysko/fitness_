package com.fitness.workout.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fitness.exercise.api.MeasurementType;
import com.fitness.plan.api.BlockType;
import com.fitness.plan.api.SetPurpose;
import com.fitness.plan.api.SetTechnique;
import com.fitness.workout.api.PersonalRecordSummary;
import com.fitness.workout.api.RecordType;
import com.fitness.workout.internal.domain.ExerciseIdentity;
import com.fitness.workout.internal.domain.PersonalRecord;
import com.fitness.workout.internal.domain.RecordedBlock;
import com.fitness.workout.internal.domain.RecordedExercise;
import com.fitness.workout.internal.domain.RecordedSession;
import com.fitness.workout.internal.domain.RecordedSet;
import com.fitness.workout.internal.domain.RecordedStep;
import com.fitness.workout.internal.domain.WorkoutSession;
import com.fitness.workout.internal.repository.WorkoutStore;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** docs/08 §8.5: found automatically when a session is put away, never typed in. */
class PersonalRecordServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-02T09:00:00Z");
    private static final ZoneId KYIV = ZoneId.of("Europe/Kyiv");
    private static final UUID USER = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID BENCH_PRESS = UUID.fromString("11111111-1111-4111-8111-111111111111");

    private final WorkoutStore store = mock(WorkoutStore.class);
    private final Map<RecordType, PersonalRecord> stored = new HashMap<>();

    private PersonalRecordService records;

    @BeforeEach
    void setUp() {
        records = new PersonalRecordService(store);
        stored.clear();
        when(store.findPersonalRecord(any(), any(), any())).thenAnswer(invocation ->
                Optional.ofNullable(stored.get((RecordType) invocation.getArgument(2))));
        when(store.savePersonalRecord(any())).thenAnswer(invocation -> {
            PersonalRecord record = invocation.getArgument(0);
            stored.put(record.getRecordType(), record);
            return record;
        });
    }

    @Test
    void allFiveRecordTypesAreDetectedAndReported() {
        WorkoutSession session = sessionWith(
                workingSet(new BigDecimal("100.00"), 5),
                workingSet(new BigDecimal("80.00"), 12));

        List<PersonalRecordSummary> set = records.applyFrom(session);

        assertThat(set).extracting(PersonalRecordSummary::recordType)
                .containsExactlyInAnyOrder(
                        RecordType.MAX_WEIGHT, RecordType.MAX_REPS, RecordType.MAX_SET_TONNAGE,
                        RecordType.MAX_ESTIMATED_1RM, RecordType.MAX_EXERCISE_TONNAGE);
        assertThat(set).allSatisfy(record -> assertThat(record.justSet()).isTrue());
        assertThat(valueOf(set, RecordType.MAX_WEIGHT)).isEqualByComparingTo("100.00");
        assertThat(valueOf(set, RecordType.MAX_REPS)).isEqualByComparingTo("12");
        assertThat(valueOf(set, RecordType.MAX_SET_TONNAGE)).isEqualByComparingTo("960");
        // 100 × (1 + 5/30) = 116.7, beating 80 × (1 + 12/30) = 112.0
        assertThat(valueOf(set, RecordType.MAX_ESTIMATED_1RM)).isEqualByComparingTo("116.7");
        assertThat(valueOf(set, RecordType.MAX_EXERCISE_TONNAGE)).isEqualByComparingTo("1460");
    }

    @Test
    void beatingARecordReplacesTheRowAndMovesItsDate() {
        records.applyFrom(sessionWith(workingSet(new BigDecimal("100.00"), 5)));
        PersonalRecord weight = stored.get(RecordType.MAX_WEIGHT);
        Instant firstAchievedAt = weight.getAchievedAt();

        WorkoutSession later = sessionWith(NOW.plus(Duration.ofDays(7)),
                workingSet(new BigDecimal("110.00"), 5));
        List<PersonalRecordSummary> beaten = records.applyFrom(later);

        assertThat(stored.get(RecordType.MAX_WEIGHT)).isSameAs(weight);
        assertThat(weight.getValue()).isEqualByComparingTo("110.00");
        assertThat(weight.getAchievedAt()).isAfter(firstAchievedAt);
        assertThat(beaten).extracting(PersonalRecordSummary::recordType)
                .contains(RecordType.MAX_WEIGHT);
    }

    @Test
    void equallingARecordLeavesTheEarlierDateAlone() {
        records.applyFrom(sessionWith(workingSet(new BigDecimal("100.00"), 5)));
        Instant firstAchievedAt = stored.get(RecordType.MAX_WEIGHT).getAchievedAt();

        List<PersonalRecordSummary> beaten = records.applyFrom(sessionWith(
                NOW.plus(Duration.ofDays(7)), workingSet(new BigDecimal("100.00"), 5)));

        assertThat(stored.get(RecordType.MAX_WEIGHT).getAchievedAt()).isEqualTo(firstAchievedAt);
        assertThat(beaten).extracting(PersonalRecordSummary::recordType)
                .doesNotContain(RecordType.MAX_WEIGHT);
    }

    @Test
    void aDropsetContributesItsFirstStep() {
        WorkoutSession session = sessionWith(new RecordedSet(
                1, SetPurpose.WORKING, SetTechnique.DROPSET, false, false, false, null, NOW, null,
                null, null, List.of(
                        new RecordedStep(new BigDecimal("100.00"), 8, null, null),
                        new RecordedStep(new BigDecimal("80.00"), 6, null, null),
                        new RecordedStep(new BigDecimal("60.00"), 5, null, null))));

        List<PersonalRecordSummary> set = records.applyFrom(session);

        // The heaviest weight is the opening step, not the lightest drop.
        assertThat(valueOf(set, RecordType.MAX_WEIGHT)).isEqualByComparingTo("100.00");
        // Strength likewise comes from the first step: 100 × (1 + 8/30) = 126.7.
        assertThat(valueOf(set, RecordType.MAX_ESTIMATED_1RM)).isEqualByComparingTo("126.7");
        // Tonnage and repetitions still sum every step.
        assertThat(valueOf(set, RecordType.MAX_SET_TONNAGE)).isEqualByComparingTo("1580");
        assertThat(valueOf(set, RecordType.MAX_REPS)).isEqualByComparingTo("19");
    }

    @Test
    void warmUpSetsSetNoRecords() {
        WorkoutSession session = sessionWith(new RecordedSet(
                1, SetPurpose.WARMUP, SetTechnique.NORMAL, false, false, false, null, NOW, null,
                null, null, List.of(new RecordedStep(new BigDecimal("200.00"), 1, null, null))));

        assertThat(records.applyFrom(session)).isEmpty();
    }

    @Test
    void anAbandonedSessionStillProducesRecords() {
        WorkoutSession session = WorkoutSession.startFree(
                UUID.randomUUID(), USER, "Day A", NOW, KYIV, NOW);
        session.replaceContents(
                content(workingSet(new BigDecimal("100.00"), 5)), identity(), UUID::randomUUID, NOW);
        session.abandon(NOW.plus(Duration.ofHours(13)));

        assertThat(records.applyFrom(session)).isNotEmpty();
    }

    private static BigDecimal valueOf(List<PersonalRecordSummary> records, RecordType type) {
        return records.stream()
                .filter(record -> record.recordType() == type)
                .findFirst()
                .orElseThrow()
                .value();
    }

    private WorkoutSession sessionWith(RecordedSet... sets) {
        return sessionWith(NOW, sets);
    }

    private WorkoutSession sessionWith(Instant startedAt, RecordedSet... sets) {
        WorkoutSession session = WorkoutSession.startFree(
                UUID.randomUUID(), USER, "Day A", startedAt, KYIV, startedAt);
        session.replaceContents(content(sets), identity(), UUID::randomUUID, startedAt);
        session.finish(startedAt.plus(Duration.ofHours(1)), startedAt);
        return session;
    }

    private static RecordedSession content(RecordedSet... sets) {
        return new RecordedSession("Day A", null, List.of(new RecordedBlock(
                BlockType.SINGLE, Math.max(1, sets.length), 120,
                List.of(new RecordedExercise(BENCH_PRESS, null, false, List.of(sets))))));
    }

    private static RecordedSet workingSet(BigDecimal weightKg, int reps) {
        return new RecordedSet(
                1, SetPurpose.WORKING, SetTechnique.NORMAL, false, false, false, null, NOW, null,
                null, null, List.of(new RecordedStep(weightKg, reps, null, null)));
    }

    private static ExerciseIdentity.Resolver identity() {
        return exerciseId -> new ExerciseIdentity("Bench press", MeasurementType.WEIGHT_REPS);
    }
}
