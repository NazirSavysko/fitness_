package com.fitness.plan.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.fitness.FitnessApplication;
import com.fitness.exercise.api.ExerciseFacade;
import com.fitness.exercise.api.ExerciseSummary;
import com.fitness.plan.api.PlanDaySnapshot;
import com.fitness.plan.api.SetPurpose;
import com.fitness.plan.api.SetTechnique;
import com.fitness.plan.internal.domain.ExerciseTargets;
import com.fitness.plan.internal.domain.PlanBlock;
import com.fitness.plan.internal.domain.PlanDay;
import com.fitness.plan.internal.domain.PlanDetails;
import com.fitness.plan.internal.domain.PlanKind;
import com.fitness.plan.internal.domain.PlannedSet;
import com.fitness.plan.internal.domain.PlannedStep;
import com.fitness.plan.internal.domain.RepRange;
import com.fitness.plan.internal.domain.TrainingPlan;
import com.fitness.plan.internal.mapper.PlanTreeMapper;
import com.fitness.plan.internal.service.PlanTreeView;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * A builder screen that fires two hundred queries is the classic failure of this module, so the
 * count is asserted rather than eyeballed.
 *
 * <p>The programme under test is the shape the prompt asks for: four days, six blocks each, four
 * planned sets each. The number of queries has to stay flat as that grows.
 */
@SpringBootTest(
        classes = FitnessApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = {
                "app.auth.private-key-path=classpath:does-not-exist.pem",
                "app.auth.public-key-path=classpath:does-not-exist.pem",
                "spring.jpa.properties.hibernate.generate_statistics=true"
        }
)
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class PlanTreeQueryCountIntegrationTest {

    private static final int DAYS = 4;
    private static final int BLOCKS_PER_DAY = 6;
    private static final int SETS_PER_EXERCISE = 4;
    private static final int QUERY_BUDGET = 15;
    /** Plan, days, blocks, exercises, their sets, their alternatives, and the steps. */
    private static final int TREE_LEVELS = 6;
    /** The six movements the programme rotates through; a plan reuses movements across its days. */
    private static final int DISTINCT_EXERCISES = 6;
    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
    private static final UUID OWNER = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17.10-alpine")
            .withDatabaseName("fitness")
            .withUsername("fitness")
            .withPassword("fitness-test-password");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.docker.compose.enabled", () -> false);
    }

    // Constructor injection, not fields. Modulith's runtime verification refuses field injection
    // inside a module, and it refuses it for the whole context: these five fields failed every
    // integration test that shared this context, not only this class's own.
    private final PlanStore store;
    private final ExerciseFacade exercises;
    private final EntityManager entityManager;
    private final EntityManagerFactory entityManagerFactory;
    private final JdbcTemplate jdbc;

    @Autowired
    PlanTreeQueryCountIntegrationTest(
            PlanStore store,
            ExerciseFacade exercises,
            EntityManager entityManager,
            EntityManagerFactory entityManagerFactory,
            JdbcTemplate jdbc
    ) {
        this.store = store;
        this.exercises = exercises;
        this.entityManager = entityManager;
        this.entityManagerFactory = entityManagerFactory;
        this.jdbc = jdbc;
    }

    private UUID planId;
    private List<UUID> catalogueIds;

    @BeforeEach
    void createProgramme() {
        catalogueIds = seedCatalogue();
        TrainingPlan plan = TrainingPlan.create(
                UUID.randomUUID(), OWNER, OWNER, PlanKind.PERSONAL,
                new PlanDetails("Upper and lower", null, null, null, 4), NOW);
        for (int dayIndex = 0; dayIndex < DAYS; dayIndex++) {
            PlanDay day = plan.addDay(UUID.randomUUID(), "Day " + (dayIndex + 1), null, NOW);
            for (int blockIndex = 0; blockIndex < BLOCKS_PER_DAY; blockIndex++) {
                PlanBlock block = day.addSingleBlock(
                        UUID.randomUUID(), UUID.randomUUID(),
                        catalogueIds.get(blockIndex % DISTINCT_EXERCISES),
                        targets(), SETS_PER_EXERCISE, 120);
                block.replaceSets(block.exercises().getFirst(), plannedSets(), UUID::randomUUID);
            }
        }
        planId = store.save(plan).getId();
        entityManager.flush();
        entityManager.clear();
    }

    /**
     * The module's own half of the read: six queries, one per level, whatever the size of the
     * programme. Nothing here may grow with the number of days, blocks or sets.
     */
    @Test
    void materialisingTheTreeCostsOneQueryPerLevel() {
        Statistics statistics = statistics();
        statistics.clear();

        TrainingPlan plan = store.loadTree(planId).orElseThrow();
        int sets = plan.days().stream()
                .flatMap(day -> day.blocks().stream())
                .flatMap(block -> block.exercises().stream())
                .mapToInt(exercise -> exercise.sets().size())
                .sum();

        assertThat(sets).isEqualTo(DAYS * BLOCKS_PER_DAY * SETS_PER_EXERCISE);
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(TREE_LEVELS);
    }

    @Test
    void theFullTreeReadStaysWithinItsQueryBudget() {
        Statistics statistics = statistics();
        statistics.clear();

        TrainingPlan plan = store.loadTree(planId).orElseThrow();
        Map<UUID, ExerciseSummary> catalogue = exercises.findAllById(PlanTreeMapper.exerciseIds(plan));
        PlanTreeView tree = PlanTreeMapper.toTree(plan, catalogue);

        long queries = statistics.getPrepareStatementCount();
        assertThat(tree.days()).hasSize(DAYS);
        assertThat(tree.days().getFirst().blocks()).hasSize(BLOCKS_PER_DAY);
        assertThat(tree.days().getFirst().blocks().getFirst().exercises().getFirst().sets())
                .hasSize(SETS_PER_EXERCISE);
        // Six for the tree, one batched catalogue lookup, and the lazy content of each distinct
        // catalogue row behind it. The last part belongs to `exercise` and grows with the number of
        // distinct movements rather than with the size of the programme.
        assertThat(queries)
                .as("queries for a plan of %d days, %d blocks each and %d sets each over %d movements",
                        DAYS, BLOCKS_PER_DAY, SETS_PER_EXERCISE, DISTINCT_EXERCISES)
                .isLessThan(QUERY_BUDGET);
    }

    @Test
    void theDaySnapshotIsMaterialisedWithoutFurtherQueries() {
        TrainingPlan plan = store.loadTree(planId).orElseThrow();
        PlanDay day = plan.days().getFirst();
        Map<UUID, ExerciseSummary> catalogue = exercises.findAllById(PlanTreeMapper.exerciseIds(day));
        PlanDaySnapshot snapshot = PlanTreeMapper.toSnapshot(day, catalogue);

        Statistics statistics = statistics();
        statistics.clear();
        entityManager.clear();

        // Reading the whole snapshot after the persistence context is gone must not touch the database.
        int steps = snapshot.blocks().stream()
                .flatMap(block -> block.exercises().stream())
                .flatMap(exercise -> exercise.sets().stream())
                .mapToInt(set -> set.steps().size())
                .sum();

        assertThat(steps).isEqualTo(BLOCKS_PER_DAY * SETS_PER_EXERCISE);
        assertThat(statistics.getPrepareStatementCount()).isZero();
    }

    private Statistics statistics() {
        return entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
    }

    private List<UUID> seedCatalogue() {
        UUID muscleGroupId = jdbc.queryForObject(
                "SELECT id FROM exercise_data.muscle_group WHERE code = 'CHEST'", UUID.class);
        List<UUID> ids = new ArrayList<>(DISTINCT_EXERCISES);
        for (int index = 0; index < DISTINCT_EXERCISES; index++) {
            UUID exerciseId = UUID.randomUUID();
            jdbc.update("""
                    INSERT INTO exercise_data.exercise
                        (id, name, primary_muscle_id, measurement_type, is_custom, owner_user_id,
                         created_at, updated_at)
                    VALUES (?, ?, ?, 'WEIGHT_REPS', FALSE, NULL, now(), now())
                    """, exerciseId, "Query fixture " + index, muscleGroupId);
            ids.add(exerciseId);
        }
        return List.copyOf(ids);
    }

    private static ExerciseTargets targets() {
        return new ExerciseTargets(
                new RepRange(8, 10), new BigDecimal("80.00"), null, null, null, null, null,
                false, SetTechnique.NORMAL, null);
    }

    private static List<PlannedSet> plannedSets() {
        List<PlannedSet> sets = new ArrayList<>(SETS_PER_EXERCISE);
        for (int index = 0; index < SETS_PER_EXERCISE; index++) {
            sets.add(new PlannedSet(
                    index == 0 ? SetPurpose.WARMUP : SetPurpose.WORKING,
                    SetTechnique.NORMAL, false, false, false,
                    List.of(new PlannedStep(new BigDecimal("80.00"), 10, null, null))));
        }
        return List.copyOf(sets);
    }
}
