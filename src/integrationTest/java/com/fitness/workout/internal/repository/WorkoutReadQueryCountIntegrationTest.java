package com.fitness.workout.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.fitness.FitnessApplication;
import com.fitness.exercise.api.MeasurementType;
import com.fitness.plan.api.BlockType;
import com.fitness.plan.api.SetPurpose;
import com.fitness.plan.api.SetTechnique;
import com.fitness.workout.api.LastPerformance;
import com.fitness.workout.internal.domain.ExerciseIdentity;
import com.fitness.workout.internal.domain.RecordedBlock;
import com.fitness.workout.internal.domain.RecordedExercise;
import com.fitness.workout.internal.domain.RecordedSession;
import com.fitness.workout.internal.domain.RecordedSet;
import com.fitness.workout.internal.domain.RecordedStep;
import com.fitness.workout.internal.domain.WorkoutSession;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * This module accumulates rows faster than any other, so the two reads that happen constantly are
 * counted rather than eyeballed: opening one session, and filling the "last time" column of the
 * workout screen.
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
class WorkoutReadQueryCountIntegrationTest {

    private static final int EXERCISES = 20;
    private static final int SETS_PER_EXERCISE = 10;
    private static final int READ_QUERY_BUDGET = 10;
    private static final Instant STARTED = Instant.parse("2026-01-02T09:00:00Z");
    private static final ZoneId KYIV = ZoneId.of("Europe/Kyiv");
    private static final UUID USER = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");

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

    @Autowired
    private WorkoutStore store;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private UUID sessionId;
    private List<UUID> exerciseIds;

    @BeforeEach
    void recordASession() {
        exerciseIds = new ArrayList<>(EXERCISES);
        for (int index = 0; index < EXERCISES; index++) {
            exerciseIds.add(UUID.randomUUID());
        }
        WorkoutSession session = WorkoutSession.startFree(
                UUID.randomUUID(), USER, "Big day", STARTED, KYIV, STARTED);
        session.replaceContents(content(), identities(), UUID::randomUUID, STARTED);
        session.finish(STARTED.plus(Duration.ofHours(2)), STARTED);
        sessionId = store.save(session).getId();
        entityManager.flush();
        entityManager.clear();
    }

    @Test
    void readingOneSessionWithTwoHundredStepsStaysWithinItsBudget() {
        Statistics statistics = statistics();
        statistics.clear();

        WorkoutSession session = store.loadTree(sessionId).orElseThrow();
        int steps = session.blocks().stream()
                .flatMap(block -> block.exercises().stream())
                .flatMap(exercise -> exercise.sets().stream())
                .mapToInt(set -> set.steps().size())
                .sum();

        assertThat(steps).isEqualTo(EXERCISES * SETS_PER_EXERCISE);
        assertThat(statistics.getPrepareStatementCount())
                .as("queries for a session of %d steps", steps)
                .isLessThan(READ_QUERY_BUDGET);
    }

    @Test
    void lastPerformanceForTwentyExercisesIsOneQuery() {
        Statistics statistics = statistics();
        statistics.clear();

        Map<UUID, LastPerformance> performances = store.lastPerformance(USER, exerciseIds);

        assertThat(performances).hasSize(EXERCISES);
        assertThat(performances.get(exerciseIds.getFirst()).sets()).hasSize(SETS_PER_EXERCISE);
        assertThat(statistics.getPrepareStatementCount())
                .as("one query however many exercises are asked about")
                .isEqualTo(1);
    }

    private Statistics statistics() {
        return entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
    }

    private RecordedSession content() {
        List<RecordedExercise> exercises = new ArrayList<>(EXERCISES);
        for (UUID exerciseId : exerciseIds) {
            List<RecordedSet> sets = new ArrayList<>(SETS_PER_EXERCISE);
            for (int index = 0; index < SETS_PER_EXERCISE; index++) {
                sets.add(new RecordedSet(
                        1, SetPurpose.WORKING, SetTechnique.NORMAL, false, false, false,
                        null, STARTED, null, null, null,
                        List.of(new RecordedStep(new BigDecimal("80.00"), 10, null, null))));
            }
            exercises.add(new RecordedExercise(exerciseId, null, false, sets));
        }
        List<RecordedBlock> blocks = new ArrayList<>(exercises.size());
        exercises.forEach(exercise -> blocks.add(
                new RecordedBlock(BlockType.SINGLE, SETS_PER_EXERCISE, 120, List.of(exercise))));
        return new RecordedSession("Big day", null, blocks);
    }

    private ExerciseIdentity.Resolver identities() {
        return exerciseId -> new ExerciseIdentity(
                "Exercise " + exerciseId, MeasurementType.WEIGHT_REPS);
    }
}
