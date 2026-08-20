package com.fitness;

import static org.assertj.core.api.Assertions.assertThat;

import com.fitness.exercise.api.ExerciseFacade;
import com.fitness.exercise.api.ExerciseSummary;
import com.fitness.plan.api.PlanBlockSnapshot;
import com.fitness.plan.api.PlanDaySnapshot;
import com.fitness.plan.api.PlanDaySummary;
import com.fitness.plan.api.PlanExerciseSnapshot;
import com.fitness.plan.api.PlanFacade;
import com.fitness.plan.api.PlanSetSnapshot;
import com.fitness.plan.api.PlanStepSnapshot;
import jakarta.persistence.Entity;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ArchitectureTest {

    @Test
    void modules_followDeclaredDependencies() {
        String property = "spring.modulith.detection-strategy";
        String previous = System.getProperty(property);
        try {
            System.setProperty(property, "explicitly-annotated");
            ApplicationModules modules = ApplicationModules.of(FitnessApplication.class);

            assertThat(modules.stream()
                    .map(module -> module.getIdentifier().toString())
                    .collect(java.util.stream.Collectors.toSet()))
                    .isEqualTo(Set.of(
                            "admin", "auth", "chat", "coaching", "exercise", "media", "notification",
                            "plan", "shared", "user", "workout"));
            modules.verify();
        } finally {
            if (previous == null) {
                System.clearProperty(property);
            } else {
                System.setProperty(property, previous);
            }
        }
    }

    /**
     * The reading contract is still the same three methods. The two counts added for docs/13 §13.1
     * are the exception docs/53 §8 allows — an aggregate is answered by the module that owns the
     * rows — and they are named here so that a fourth <em>reading</em> method cannot arrive quietly.
     */
    @Test
    void exerciseFacade_keepsItsMinimalReadingContractPlusTheAdministrationCounts() throws Exception {
        assertThat(ExerciseFacade.class.getDeclaredMethods())
                .extracting(Method::getName)
                .containsExactlyInAnyOrder(
                        "findById", "findAllById", "isUsableBy",
                        "countCommonExercises", "countPendingSubmissions");

        Method findById = ExerciseFacade.class.getDeclaredMethod("findById", UUID.class);
        assertThat(findById.getReturnType()).isEqualTo(Optional.class);
        assertThat(findById.getGenericReturnType().getTypeName())
                .isEqualTo("java.util.Optional<com.fitness.exercise.api.ExerciseSummary>");

        Method findAllById = ExerciseFacade.class.getDeclaredMethod("findAllById", Collection.class);
        assertThat(findAllById.getReturnType()).isEqualTo(Map.class);
        assertThat(findAllById.getGenericParameterTypes()[0].getTypeName())
                .isEqualTo("java.util.Collection<java.util.UUID>");
        assertThat(findAllById.getGenericReturnType().getTypeName())
                .isEqualTo("java.util.Map<java.util.UUID, com.fitness.exercise.api.ExerciseSummary>");

        Method isUsableBy = ExerciseFacade.class.getDeclaredMethod("isUsableBy", UUID.class, UUID.class);
        assertThat(isUsableBy.getReturnType()).isEqualTo(boolean.class);
        assertThat(isUsableBy.getParameterTypes()).containsExactly(UUID.class, UUID.class);
        assertThat(ExerciseSummary.class.isRecord()).isTrue();
    }

    /**
     * The day snapshot is the contract {@code workout} will be built against, so its shape is
     * pinned here: plain records all the way down, no entity and no lazy reference anywhere.
     */
    @Test
    void planFacadeExposesThreeMethodsAndASnapshotOfPlainRecords() throws Exception {
        assertThat(PlanFacade.class.getDeclaredMethods())
                .extracting(Method::getName)
                .containsExactlyInAnyOrder("findActivePlanId", "listDaysOfActivePlan", "getDaySnapshot");

        Method snapshot = PlanFacade.class.getDeclaredMethod("getDaySnapshot", UUID.class, UUID.class);
        assertThat(snapshot.getGenericReturnType().getTypeName())
                .isEqualTo("java.util.Optional<com.fitness.plan.api.PlanDaySnapshot>");

        for (Class<?> type : List.of(
                PlanDaySnapshot.class,
                PlanBlockSnapshot.class,
                PlanExerciseSnapshot.class,
                PlanSetSnapshot.class,
                PlanStepSnapshot.class,
                PlanDaySummary.class)) {
            assertThat(type.isRecord()).as("%s is a record", type.getSimpleName()).isTrue();
            for (Field field : type.getDeclaredFields()) {
                assertThat(field.getType().getAnnotation(Entity.class))
                        .as("%s.%s must not be an entity", type.getSimpleName(), field.getName())
                        .isNull();
                assertThat(field.getType().getName())
                        .as("%s.%s must not reach into the internals of the module",
                                type.getSimpleName(), field.getName())
                        .doesNotContain(".internal.");
            }
        }
    }
}
