package com.fitness.plan.spi;

import static org.assertj.core.api.Assertions.assertThat;

import com.fitness.plan.spi.temporary.TemporaryPortImplementation;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AssignableTypeFilter;

/**
 * The stand-ins are a seam, not a habit. This fails the moment a second implementation appears
 * beside a temporary one instead of replacing it — and equally if a port that has been taken over
 * for real quietly grows a stand-in again.
 */
class TemporaryPortImplementationsTest {

    @Test
    void coachingIsStillWaitingForItsModule() {
        Class<?> implementation = onlyImplementationOf(CoachingPort.class);

        TemporaryPortImplementation marker =
                implementation.getAnnotation(TemporaryPortImplementation.class);
        assertThat(marker)
                .as("%s must be marked as a temporary stand-in", implementation.getName())
                .isNotNull();
        assertThat(marker.replacedBy()).isEqualTo("coaching");
    }

    /** {@code workout} exists now, so the stand-in it replaced must be gone rather than beside it. */
    @Test
    void workoutStatusIsAnsweredForRealAndNoStandInSurvives() {
        Class<?> implementation = onlyImplementationOf(WorkoutStatusPort.class);

        assertThat(implementation.getName()).isEqualTo(
                "com.fitness.workout.internal.service.WorkoutStatusAdapter");
        assertThat(implementation.getAnnotation(TemporaryPortImplementation.class))
                .as("the real implementation must not be marked temporary")
                .isNull();
    }

    private static Class<?> onlyImplementationOf(Class<?> port) {
        ClassPathScanningCandidateComponentProvider scanner =
                new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AssignableTypeFilter(port));

        Set<Class<?>> implementations = scanner.findCandidateComponents("com.fitness").stream()
                .map(BeanDefinition::getBeanClassName)
                .map(TemporaryPortImplementationsTest::load)
                .collect(Collectors.toSet());

        assertThat(implementations)
                .as("implementations of %s", port.getSimpleName())
                .hasSize(1);
        return implementations.iterator().next();
    }

    private static Class<?> load(String className) {
        try {
            return Class.forName(className);
        } catch (ClassNotFoundException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
