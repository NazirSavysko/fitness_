package com.fitness.workout.spi;

import static org.assertj.core.api.Assertions.assertThat;

import com.fitness.exercise.spi.ExerciseUsagePort;
import com.fitness.exercise.spi.ExerciseUsageSource;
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

    /**
     * {@code media} has arrived, and with it the last stand-in in this module is gone.
     *
     * <p>Until now {@code TemporaryMediaAdapter} answered every media question with a polite
     * nothing, which meant {@code WorkoutVideoController} accepted uploads that went nowhere. This
     * asserts the replacement is real and that no stand-in for this port is left on the classpath.
     */
    @Test
    void mediaIsAnsweredForRealAndTheStandInIsGone() {
        Class<?> implementation = onlyImplementationOf(MediaPort.class);

        assertThat(implementation.getName())
                .isEqualTo("com.fitness.workout.internal.service.MediaAdapter");
        assertThat(implementation.getAnnotation(TemporaryPortImplementation.class)).isNull();
    }

    /** Every port this module declares is now answered by the module that owns the data. */
    @Test
    void noStandInIsLeftInThisModule() {
        assertThat(implementationsOf(MediaPort.class)).allSatisfy(implementation ->
                assertThat(implementation.getAnnotation(TemporaryPortImplementation.class)).isNull());
        assertThat(implementationsOf(CoachingPort.class)).allSatisfy(implementation ->
                assertThat(implementation.getAnnotation(TemporaryPortImplementation.class)).isNull());
    }

    @Test
    void coachingIsAnsweredForRealAndTheStandInIsGone() {
        Class<?> implementation = onlyImplementationOf(CoachingPort.class);

        assertThat(implementation.getName())
                .isEqualTo("com.fitness.workout.internal.service.CoachingAdapter");
        assertThat(implementation.getAnnotation(TemporaryPortImplementation.class)).isNull();
    }

    /**
     * docs/04 §4.7. This port is deliberately answered by more than one module, and that is the
     * whole point of it: {@code exercise} sits below both {@code plan} and {@code workout} and
     * cannot ask either of them anything.
     *
     * <p>It used to have a single implementation, here in {@code workout}, which meant it answered
     * for recorded sessions only. An exercise planned in a programme was invisible to the catalogue
     * and its deletion was refused by a foreign key, reported to the person as a bare conflict.
     *
     * <p>So this asserts the opposite of what it once did: both modules contribute, each names a
     * distinct source, and neither is a stand-in.
     */
    @Test
    void exerciseUsageIsAnsweredByEveryModuleThatCanHoldAReference() {
        Set<Class<?>> implementations = implementationsOf(ExerciseUsagePort.class);

        assertThat(implementations).extracting(Class::getName).containsExactlyInAnyOrder(
                "com.fitness.workout.internal.service.ExerciseUsageAdapter",
                "com.fitness.plan.internal.service.ExerciseUsageAdapter");
        assertThat(implementations).allSatisfy(implementation -> {
            assertThat(implementation.getAnnotation(TemporaryPortImplementation.class)).isNull();
            assertThat(implementation.getAnnotation(
                    com.fitness.plan.spi.temporary.TemporaryPortImplementation.class)).isNull();
        });
    }

    /** Two contributors reporting the same source would make the combined answer ambiguous. */
    @Test
    void everyExerciseUsageContributorNamesADistinctSource() {
        Set<ExerciseUsageSource> sources = implementationsOf(ExerciseUsagePort.class).stream()
                .map(WorkoutPortImplementationsTest::sourceOf)
                .collect(Collectors.toSet());

        assertThat(sources).containsExactlyInAnyOrder(
                ExerciseUsageSource.RECORDED_SESSION, ExerciseUsageSource.TRAINING_PROGRAMME);
    }

    private static ExerciseUsageSource sourceOf(Class<?> implementation) {
        try {
            // Instantiated without its repository: source() must not touch one.
            return ((ExerciseUsagePort) implementation
                    .getDeclaredConstructor(implementation.getDeclaredFields()[0].getType())
                    .newInstance(new Object[]{null})).source();
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(
                    "Could not read the source of " + implementation.getName(), exception);
        }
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
        Set<Class<?>> implementations = implementationsOf(port);

        assertThat(implementations)
                .as("implementations of %s", port.getSimpleName())
                .hasSize(1);
        return implementations.iterator().next();
    }

    private static Set<Class<?>> implementationsOf(Class<?> port) {
        ClassPathScanningCandidateComponentProvider scanner =
                new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AssignableTypeFilter(port));

        return scanner.findCandidateComponents("com.fitness").stream()
                .map(BeanDefinition::getBeanClassName)
                .map(WorkoutPortImplementationsTest::load)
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
