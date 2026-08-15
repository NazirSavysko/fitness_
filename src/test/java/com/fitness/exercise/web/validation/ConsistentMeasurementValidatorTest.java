package com.fitness.exercise.web.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fitness.exercise.api.MeasurementType;
import com.fitness.exercise.internal.domain.Difficulty;
import com.fitness.exercise.internal.domain.ExerciseCharacter;
import com.fitness.exercise.internal.domain.Laterality;
import com.fitness.exercise.internal.domain.MovementType;
import com.fitness.exercise.internal.service.ExerciseReferenceService;
import com.fitness.exercise.internal.video.VideoUrlResolver;
import com.fitness.exercise.internal.video.VimeoUrlParser;
import com.fitness.exercise.internal.video.YouTubeUrlParser;
import com.fitness.exercise.web.dto.ExerciseMutationRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import jakarta.validation.groups.Default;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

class ConsistentMeasurementValidatorTest {

    private final UUID muscleGroupId = UUID.randomUUID();
    private final UUID equipmentId = UUID.randomUUID();
    private ExerciseReferenceService references;
    private Validator validator;
    private GenericApplicationContext context;

    @BeforeEach
    void setUp() {
        references = mock(ExerciseReferenceService.class);
        when(references.isKnownMuscleGroup(any())).thenReturn(true);
        when(references.unknownEquipmentIds(any())).thenReturn(Set.of());
        when(references.activeEquipmentCodes(any())).thenReturn(Set.of());

        context = new GenericApplicationContext();
        context.registerBean(ExerciseReferenceService.class, () -> references);
        context.registerBean(VideoUrlResolver.class, () -> new VideoUrlResolver(
                List.of(new YouTubeUrlParser(), new VimeoUrlParser())
        ));
        context.refresh();
        LocalValidatorFactoryBean factory = new LocalValidatorFactoryBean();
        factory.setApplicationContext(context);
        factory.afterPropertiesSet();
        validator = factory;
    }

    @AfterEach
    void tearDown() {
        context.close();
    }

    @Test
    void weightedRepsOnlyTargetsMeasurementType() {
        when(references.activeEquipmentCodes(any())).thenReturn(Set.of("BARBELL"));

        assertThat(paths(request(MeasurementType.REPS_ONLY, null, null, null), Default.class, OnCreate.class))
                .containsExactly("measurementType");
    }

    @Test
    void distanceIsolationTargetsCharacter() {
        assertThat(paths(request(
                MeasurementType.DISTANCE_TIME,
                ExerciseCharacter.ISOLATION,
                null,
                null
        ), Default.class, OnCreate.class)).containsExactly("character");
    }

    @Test
    void unilateralCardioTargetsLaterality() {
        assertThat(paths(request(
                MeasurementType.TIME,
                null,
                MovementType.CARDIO,
                Laterality.UNILATERAL
        ), Default.class, OnCreate.class)).containsExactly("laterality");
    }

    @Test
    void validationGroupsRequireMeasurementOnlyOnCreate() {
        ExerciseMutationRequest request = request(null, null, null, null);

        assertThat(paths(request, Default.class, OnCreate.class)).containsExactly("measurementType");
        assertThat(paths(request, Default.class, OnUpdate.class)).isEmpty();
    }

    @Test
    void repositoryBackedReferenceValidatorsRejectUnknownOrInactiveIds() {
        when(references.isKnownMuscleGroup(muscleGroupId)).thenReturn(false);
        when(references.unknownEquipmentIds(List.of(equipmentId))).thenReturn(Set.of(equipmentId));

        assertThat(new KnownMuscleGroupValidator(references).isValid(muscleGroupId, null)).isFalse();
        assertThat(new KnownEquipmentValidator(references).isValid(List.of(equipmentId), null)).isFalse();
        assertThat(new KnownEquipmentValidator(references).isValid(null, null)).isTrue();
    }

    private ExerciseMutationRequest request(
            MeasurementType measurementType,
            ExerciseCharacter character,
            MovementType movementType,
            Laterality laterality) {
        return new ExerciseMutationRequest(
                "Deadlift",
                null,
                null,
                muscleGroupId,
                List.of(),
                List.of(equipmentId),
                measurementType,
                character,
                movementType,
                Difficulty.BEGINNER,
                laterality,
                null,
                List.of(),
                List.of()
        );
    }

    private Set<String> paths(ExerciseMutationRequest request, Class<?>... groups) {
        return validator.validate(request, groups).stream()
                .map(ConstraintViolation::getPropertyPath)
                .map(Object::toString)
                .collect(java.util.stream.Collectors.toSet());
    }
}
