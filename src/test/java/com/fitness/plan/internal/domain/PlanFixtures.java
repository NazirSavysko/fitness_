package com.fitness.plan.internal.domain;

import com.fitness.exercise.api.ExerciseSummary;
import com.fitness.exercise.api.MeasurementType;
import com.fitness.plan.api.SetTechnique;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/** Shared fixtures for the domain tests. */
final class PlanFixtures {

    static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
    static final UUID OWNER = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    static final UUID TRAINER = UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");
    static final UUID CLIENT = UUID.fromString("cccccccc-cccc-4ccc-8ccc-cccccccccccc");
    static final UUID BENCH_PRESS = UUID.fromString("11111111-1111-4111-8111-111111111111");
    static final UUID FLYES = UUID.fromString("22222222-2222-4222-8222-222222222222");
    static final UUID DIPS = UUID.fromString("33333333-3333-4333-8333-333333333333");
    static final UUID ROWS = UUID.fromString("44444444-4444-4444-8444-444444444444");

    static final Supplier<UUID> IDENTIFIERS = UUID::randomUUID;

    private PlanFixtures() {
    }

    static TrainingPlan plan() {
        return TrainingPlan.create(
                UUID.randomUUID(), OWNER, OWNER, PlanKind.PERSONAL, details("Upper and lower"), NOW);
    }

    static TrainingPlan template() {
        return TrainingPlan.create(
                UUID.randomUUID(), TRAINER, TRAINER, PlanKind.TEMPLATE, details("Beginner template"), NOW);
    }

    static PlanDetails details(String name) {
        return new PlanDetails(name, "Four weeks", PlanGoal.MUSCLE, PlanLevel.INTERMEDIATE, 4);
    }

    static PlanDay day(TrainingPlan plan, String name) {
        return plan.addDay(UUID.randomUUID(), name, null, NOW);
    }

    static PlanBlock single(PlanDay day, UUID exerciseId) {
        return day.addSingleBlock(
                UUID.randomUUID(), UUID.randomUUID(), exerciseId, targets(new BigDecimal("80.00")), 3, 120);
    }

    static ExerciseTargets targets(@Nullable BigDecimal weightKg) {
        return new ExerciseTargets(
                RepRange.exactly(10), weightKg, null, null, null, null, null,
                false, SetTechnique.NORMAL, null);
    }

    static ExerciseTargets targets(RepRange reps, @Nullable BigDecimal weightKg, SetTechnique technique) {
        return new ExerciseTargets(
                reps, weightKg, null, null, null, null, null, false, technique, null);
    }

    static Map<UUID, ExerciseSummary> catalogue() {
        Map<UUID, ExerciseSummary> summaries = new HashMap<>();
        for (UUID exerciseId : List.of(BENCH_PRESS, FLYES, DIPS, ROWS)) {
            summaries.put(exerciseId, new ExerciseSummary(
                    exerciseId, "Exercise " + exerciseId, "Chest", MeasurementType.WEIGHT_REPS, null, null, false));
        }
        return Map.copyOf(summaries);
    }
}
