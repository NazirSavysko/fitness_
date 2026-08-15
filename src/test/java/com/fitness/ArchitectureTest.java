package com.fitness;

import static org.assertj.core.api.Assertions.assertThat;

import com.fitness.exercise.api.ExerciseFacade;
import com.fitness.exercise.api.ExerciseSummary;
import java.lang.reflect.Method;
import java.util.Collection;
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
                    .isEqualTo(Set.of("auth", "exercise", "shared", "user"));
            modules.verify();
        } finally {
            if (previous == null) {
                System.clearProperty(property);
            } else {
                System.setProperty(property, previous);
            }
        }
    }

    @Test
    void exerciseFacade_keepsItsMinimalThreeMethodContract() throws Exception {
        assertThat(ExerciseFacade.class.getDeclaredMethods())
                .extracting(Method::getName)
                .containsExactlyInAnyOrder("findById", "findAllById", "isUsableBy");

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
}
