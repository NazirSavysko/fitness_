package com.fitness.workout.internal.domain;

import com.fitness.exercise.api.MeasurementType;
import com.fitness.plan.api.BlockType;
import com.fitness.plan.api.SetPurpose;
import com.fitness.plan.api.SetTechnique;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/** Shared fixtures for the workout domain tests. */
final class WorkoutFixtures {

    static final Instant NOW = Instant.parse("2026-01-01T09:00:00Z");
    static final ZoneId KYIV = ZoneId.of("Europe/Kyiv");
    static final UUID USER = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    static final UUID BENCH_PRESS = UUID.fromString("11111111-1111-4111-8111-111111111111");
    static final UUID FLYES = UUID.fromString("22222222-2222-4222-8222-222222222222");
    static final UUID PLANK = UUID.fromString("33333333-3333-4333-8333-333333333333");
    static final UUID PULL_UPS = UUID.fromString("44444444-4444-4444-8444-444444444444");

    static final Supplier<UUID> IDENTIFIERS = UUID::randomUUID;

    private WorkoutFixtures() {
    }

    static WorkoutSession freeSession() {
        return WorkoutSession.startFree(UUID.randomUUID(), USER, "Free session", NOW, KYIV, NOW);
    }

    static ExerciseIdentity.Resolver identities() {
        Map<UUID, ExerciseIdentity> known = Map.of(
                BENCH_PRESS, new ExerciseIdentity("Bench press", MeasurementType.WEIGHT_REPS),
                FLYES, new ExerciseIdentity("Dumbbell flyes", MeasurementType.WEIGHT_REPS),
                PLANK, new ExerciseIdentity("Plank", MeasurementType.TIME),
                PULL_UPS, new ExerciseIdentity("Pull ups", MeasurementType.REPS_ONLY));
        return exerciseId -> {
            ExerciseIdentity identity = known.get(exerciseId);
            if (identity == null) {
                throw new IllegalStateException("No fixture identity for " + exerciseId);
            }
            return identity;
        };
    }

    static RecordedStep step(String weightKg, int reps) {
        return new RecordedStep(new BigDecimal(weightKg), reps, null, null);
    }

    static RecordedSet workingSet(int roundNumber, RecordedStep... steps) {
        return set(roundNumber, SetPurpose.WORKING, SetTechnique.NORMAL, steps);
    }

    static RecordedSet warmUpSet(int roundNumber, RecordedStep... steps) {
        return set(roundNumber, SetPurpose.WARMUP, SetTechnique.NORMAL, steps);
    }

    static RecordedSet set(
            int roundNumber, SetPurpose purpose, SetTechnique technique, RecordedStep... steps) {
        return new RecordedSet(
                roundNumber, purpose, technique, false, false, false, null, NOW, null,
                null, null, List.of(steps));
    }

    static RecordedBlock single(UUID exerciseId, RecordedSet... sets) {
        return new RecordedBlock(
                BlockType.SINGLE, Math.max(1, sets.length), 120,
                List.of(new RecordedExercise(exerciseId, null, false, List.of(sets))));
    }

    static RecordedSession session(RecordedBlock... blocks) {
        return new RecordedSession("Day A", null, List.of(blocks));
    }
}
