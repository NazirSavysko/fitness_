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
 * Both ports this module declared are answered for real now. The test pins that: exactly one
 * implementation each, and neither of them a stand-in. It fails if a temporary adapter ever
 * reappears beside a real one.
 */
class TemporaryPortImplementationsTest {

    @Test
    void coachingIsAnsweredForRealAndNoStandInSurvives() {
        assertReal(CoachingPort.class, "com.fitness.plan.internal.service.CoachingAdapter");
    }

    @Test
    void workoutStatusIsAnsweredForRealAndNoStandInSurvives() {
        assertReal(
                WorkoutStatusPort.class, "com.fitness.workout.internal.service.WorkoutStatusAdapter");
    }

    /** Nothing in the module is marked temporary any more; the package exists only for its marker. */
    @Test
    void noTemporaryImplementationRemainsAnywhere() {
        ClassPathScanningCandidateComponentProvider scanner =
                new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new org.springframework.core.type.filter.AnnotationTypeFilter(
                TemporaryPortImplementation.class));

        assertThat(scanner.findCandidateComponents("com.fitness.plan"))
                .as("stand-ins left in plan")
                .isEmpty();
    }

    private static void assertReal(Class<?> port, String expectedImplementation) {
        Set<Class<?>> implementations = implementationsOf(port);

        assertThat(implementations).as("implementations of %s", port.getSimpleName()).hasSize(1);
        Class<?> implementation = implementations.iterator().next();
        assertThat(implementation.getName()).isEqualTo(expectedImplementation);
        assertThat(implementation.getAnnotation(TemporaryPortImplementation.class))
                .as("the real implementation must not be marked temporary")
                .isNull();
    }

    private static Set<Class<?>> implementationsOf(Class<?> port) {
        ClassPathScanningCandidateComponentProvider scanner =
                new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AssignableTypeFilter(port));
        return scanner.findCandidateComponents("com.fitness").stream()
                .map(BeanDefinition::getBeanClassName)
                .map(TemporaryPortImplementationsTest::load)
                .collect(Collectors.toSet());
    }

    private static Class<?> load(String className) {
        try {
            return Class.forName(className);
        } catch (ClassNotFoundException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
