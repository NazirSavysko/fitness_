package com.fitness.exercise.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.fitness.FitnessApplication;
import com.fitness.exercise.api.MeasurementType;
import com.fitness.exercise.internal.domain.Exercise;
import com.fitness.exercise.internal.domain.ExerciseCharacter;
import com.fitness.exercise.internal.domain.ExerciseName;
import com.fitness.exercise.internal.domain.ExerciseSubmission;
import com.fitness.exercise.internal.mapper.ExerciseMapper;
import com.fitness.exercise.internal.seed.ExerciseSeedLoader;
import com.fitness.exercise.internal.seed.ExerciseSeedProperties;
import com.fitness.exercise.internal.service.ExerciseSearchQuery;
import jakarta.persistence.EntityManager;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(
        classes = FitnessApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = {
                "spring.security.oauth2.resourceserver.jwt.issuer-uri=https://issuer.integration.test",
                "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=http://127.0.0.1:9/unused-jwks"
        }
)
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class ExerciseVisibilityIntegrationTest {

    private static final UUID OWNER = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID OTHER_USER = UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");
    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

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
    private ExerciseStore store;

    @Autowired
    private MuscleGroupRepository muscleGroups;

    @Autowired
    private EquipmentRepository equipment;

    @Autowired
    private ExerciseFavoriteRepository favorites;

    @Autowired
    private ExerciseSubmissionStore submissions;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private ExerciseSeedLoader seedLoader;

    private Exercise common;
    private Exercise own;
    private Exercise hiddenOwn;
    private Exercise otherUsers;

    @BeforeEach
    void createCatalogueRows() {
        var chest = muscleGroups.findByCodeAndActiveTrue("CHEST").orElseThrow();
        var bodyweight = equipment.findByCodeAndActiveTrue("BODYWEIGHT").orElseThrow();

        common = Exercise.common(UUID.fromString("10000000-1000-7000-8000-000000000001"),
                "integration-common", "en", new ExerciseName("Base push up"), chest,
                MeasurementType.REPS_ONLY, NOW);
        own = Exercise.personal(UUID.fromString("10000000-1000-7000-8000-000000000002"), OWNER,
                "en", new ExerciseName("Owner push up"), chest, MeasurementType.REPS_ONLY, NOW);
        hiddenOwn = Exercise.personal(UUID.fromString("10000000-1000-7000-8000-000000000003"), OWNER,
                "en", new ExerciseName("Hidden push up"), chest, MeasurementType.REPS_ONLY, NOW);
        otherUsers = Exercise.personal(UUID.fromString("10000000-1000-7000-8000-000000000004"), OTHER_USER,
                "en", new ExerciseName("Private push up"), chest, MeasurementType.REPS_ONLY, NOW);

        for (Exercise exercise : java.util.List.of(common, own, hiddenOwn, otherUsers)) {
            exercise.replaceEquipment(Set.of(bodyweight), NOW);
            exercise.reviseClassification(chest, MeasurementType.REPS_ONLY, null,
                    ExerciseCharacter.COMPOUND, null, null, false, NOW);
            store.save(exercise);
        }
        hiddenOwn.hide(NOW);
        common.upsertTranslation("uk", "Віджимання", "Український опис", null, NOW);
        entityManager.flush();
        entityManager.clear();
    }

    @Test
    void everySearchCombinationKeepsVisibilityAndHiddenScopes() {
        Exercise persistedCommon = store.findVisibleById(common.getId(), OWNER).orElseThrow();
        Exercise persistedOther = store.findVisibleById(otherUsers.getId(), OTHER_USER).orElseThrow();
        store.addFavourite(OWNER, persistedCommon, NOW);
        store.addFavourite(OWNER, persistedOther, NOW);

        assertVisibleIds(query(null, Set.of(), false), common.getId(), own.getId());
        assertVisibleIds(query("push", Set.of(), false), common.getId(), own.getId());
        assertVisibleIds(query(null,
                Set.of(equipment.findByCodeAndActiveTrue("BODYWEIGHT").orElseThrow().getId()), false),
                common.getId(), own.getId());
        assertVisibleIds(query(null, Set.of(), true), own.getId());
        var chestId = muscleGroups.findByCodeAndActiveTrue("CHEST").orElseThrow().getId();
        var bodyweightId = equipment.findByCodeAndActiveTrue("BODYWEIGHT").orElseThrow().getId();
        assertVisibleIds(new ExerciseSearchQuery(
                "push", chestId, Set.of(bodyweightId), ExerciseCharacter.COMPOUND,
                null, false, true, "en"), common.getId());

        assertThat(store.findVisibleById(otherUsers.getId(), OWNER)).isEmpty();
        assertThat(store.findVisibleById(hiddenOwn.getId(), OWNER)).isPresent();
        assertThat(store.findUsableById(hiddenOwn.getId(), OWNER)).isEmpty();
    }

    @Test
    void searchUsesOnlyTheRequestedTranslationAndRetainsBaseNameSearch() {
        assertVisibleIds(new ExerciseSearchQuery(
                "віджим", null, Set.of(), null, null, false, false, "uk"), common.getId());
        assertVisibleIds(new ExerciseSearchQuery(
                "віджим", null, Set.of(), null, null, false, false, "fr"));
        assertVisibleIds(new ExerciseSearchQuery(
                "base push", null, Set.of(), null, null, false, false, "fr"), common.getId());
    }

    @Test
    void cardMappingFallsBackToNonEmptyBaseNameWhenTranslationIsMissing() {
        Exercise persisted = store.findVisibleById(common.getId(), OWNER).orElseThrow();

        assertThat(ExerciseMapper.localizedName(persisted, "uk")).isEqualTo("Віджимання");
        assertThat(ExerciseMapper.localizedName(persisted, "fr")).isEqualTo("Base push up");
        assertThat(ExerciseMapper.localizedName(persisted, "fr")).isNotBlank();
    }

    @Test
    void saveAndFlushAdvancesVersionBeforeTheResponseWouldBeMapped() {
        Exercise persisted = store.findOwnedById(own.getId(), OWNER).orElseThrow();
        long initial = persisted.version();

        persisted.hide(NOW.plusSeconds(1));
        store.saveAndFlush(persisted);
        long afterHide = persisted.version();
        persisted.restore(NOW.plusSeconds(2));
        store.saveAndFlush(persisted);

        assertThat(afterHide).isEqualTo(initial + 1);
        assertThat(persisted.version()).isEqualTo(afterHide + 1);
    }

    @Test
    void repeatedFavouriteInsertIsIdempotent() {
        Exercise persisted = store.findVisibleById(common.getId(), OWNER).orElseThrow();

        store.addFavourite(OWNER, persisted, NOW);
        store.addFavourite(OWNER, persisted, NOW.plusSeconds(1));

        assertThat(favorites.count()).isEqualTo(1);
    }

    @Test
    void submissionFlushAdvancesVersionBeforeEtagMapping() {
        Exercise persisted = store.findOwnedById(own.getId(), OWNER).orElseThrow();
        ExerciseSubmission submission = submissions.save(new ExerciseSubmission(
                UUID.randomUUID(), persisted, OWNER, NOW));
        long initial = submission.version();

        submission.withdraw(OWNER, NOW.plusSeconds(1));
        submissions.save(submission);

        assertThat(initial).isZero();
        assertThat(submission.version()).isEqualTo(initial + 1);
    }

    @Test
    void seedLoaderRunTwiceKeepsTheSamePostgreSqlRowsAndMediaIds() throws Exception {
        long before = store.countImported();
        ExerciseSeedProperties properties = new ExerciseSeedProperties(
                resourcePath("exercise-seed/sample-exercises.json").toString(),
                resourcePath("exercise-seed/images").toString(),
                "classpath:exercise-seed/free-exercise-db-mapping.properties",
                true,
                1024 * 1024,
                1024 * 1024);

        var first = seedLoader.importCatalogue(properties);
        UUID firstPushUpImage = store.findByExternalId("fixture-push-up").orElseThrow().getImageMediaId();
        UUID firstPlankImage = store.findByExternalId("fixture-plank").orElseThrow().getImageMediaId();
        var second = seedLoader.importCatalogue(properties);

        assertThat(first.rowsRead()).isEqualTo(2);
        assertThat(first.importedRowCount()).isEqualTo(before + 2);
        assertThat(second.rowsRead()).isEqualTo(2);
        assertThat(second.importedRowCount()).isEqualTo(before + 2);
        assertThat(store.countImported()).isEqualTo(before + 2);
        assertThat(store.findByExternalId("fixture-push-up").orElseThrow().getImageMediaId())
                .isEqualTo(firstPushUpImage).isNotNull();
        assertThat(store.findByExternalId("fixture-plank").orElseThrow().getImageMediaId())
                .isEqualTo(firstPlankImage).isNotNull();
    }

    private ExerciseSearchQuery query(String name, Set<UUID> equipmentIds, boolean ownOnly) {
        return new ExerciseSearchQuery(name, null, equipmentIds, ExerciseCharacter.COMPOUND,
                null, ownOnly, false, "en");
    }

    private void assertVisibleIds(ExerciseSearchQuery query, UUID... expectedIds) {
        assertThat(store.search(OWNER, query, PageRequest.of(0, 50)).getContent())
                .extracting(Exercise::getId)
                .containsExactlyInAnyOrder(expectedIds);
    }

    private static Path resourcePath(String name) throws URISyntaxException {
        var resource = ExerciseVisibilityIntegrationTest.class.getClassLoader().getResource(name);
        if (resource == null) {
            throw new IllegalStateException("Missing integration-test resource " + name);
        }
        return Path.of(resource.toURI());
    }
}
