package com.fitness.workout.spi;

import static org.assertj.core.api.Assertions.assertThat;

import com.fitness.exercise.spi.ExerciseUsagePort;
import com.fitness.workout.spi.temporary.TemporaryPortImplementation;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AssignableTypeFilter;

/**
 * Two ports this module declares are still waiting for their modules, and one it has just taken
 * over for real. The test pins both directions: a stand-in must be marked as one, and a port that
 * {@code workout} now answers must have no stand-in left anywhere on the classpath.
 */
class WorkoutPortImplementationsTest {

    /** {@code media} is the last module still waiting; {@code coaching} arrived and took its port. */
    @Test
    void mediaIsStillAStandIn() {
        assertStandIn(MediaPort.class, "media");
    }

    @Test
    void coachingIsAnsweredForRealAndTheStandInIsGone() {
        Class<?> implementation = onlyImplementationOf(CoachingPort.class);

        assertThat(implementation.getName())
                .isEqualTo("com.fitness.workout.internal.service.CoachingAdapter");
        assertThat(implementation.getAnnotation(TemporaryPortImplementation.class)).isNull();
    }

    @Test
    void exerciseUsageIsAnsweredForRealAndTheStandInIsGone() {
        Class<?> implementation = onlyImplementationOf(ExerciseUsagePort.class);

        assertThat(implementation.getName())
                .isEqualTo("com.fitness.workout.internal.service.ExerciseUsageAdapter");
        assertThat(implementation.getAnnotation(TemporaryPortImplementation.class)).isNull();
        assertThat(implementation.getAnnotation(
                com.fitness.plan.spi.temporary.TemporaryPortImplementation.class)).isNull();
    }

    private static void assertStandIn(Class<?> port, String replacedBy) {
        Class<?> implementation = onlyImplementationOf(port);
        TemporaryPortImplementation marker =
                implementation.getAnnotation(TemporaryPortImplementation.class);
        assertThat(marker)
                .as("%s must be marked as a temporary stand-in", implementation.getName())
                .isNotNull();
        assertThat(marker.replacedBy()).isEqualTo(replacedBy);
    }

    private static Class<?> onlyImplementationOf(Class<?> port) {
        ClassPathScanningCandidateComponentProvider scanner =
                new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AssignableTypeFilter(port));

        Set<Class<?>> implementations = scanner.findCandidateComponents("com.fitness").stream()
                .map(BeanDefinition::getBeanClassName)
                .map(WorkoutPortImplementationsTest::load)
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
