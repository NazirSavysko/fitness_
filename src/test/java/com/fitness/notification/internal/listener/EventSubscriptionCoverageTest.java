package com.fitness.notification.internal.listener;

import static org.assertj.core.api.Assertions.assertThat;

import com.fitness.auth.api.event.AccountBlocked;
import com.fitness.auth.api.event.AccountDeleted;
import com.fitness.auth.api.event.AccountDeletionRequested;
import com.fitness.auth.api.event.AccountRegistered;
import com.fitness.auth.api.event.PasswordResetRequested;
import com.fitness.chat.api.event.MessageSent;
import com.fitness.chat.api.event.VideoCommented;
import com.fitness.chat.api.event.WorkoutCommented;
import com.fitness.coaching.api.event.CoachingRelationDeclined;
import com.fitness.coaching.api.event.CoachingRelationEnded;
import com.fitness.coaching.api.event.CoachingRelationEstablished;
import com.fitness.coaching.api.event.CoachingRelationRequested;
import com.fitness.coaching.api.event.CoachingRelationSuspended;
import com.fitness.exercise.api.event.ExerciseSubmissionReviewed;
import com.fitness.media.api.event.MediaExpiringSoon;
import com.fitness.plan.api.event.PlanAssignedToClient;
import com.fitness.workout.api.event.ClientInactive;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AssignableTypeFilter;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * docs/12 §12.1 says every notification must have a publishing module, and docs/21 §21.7 names them.
 * This is the other half of that promise: every one of those events has a subscriber here.
 *
 * <p>It also pins the ones that deliberately have <strong>none</strong>. An event nobody listens to
 * is a decision, and a decision that is not written down is indistinguishable from an oversight.
 */
class EventSubscriptionCoverageTest {

    /** docs/21 §21.7, plus the submission review docs/13 §13.1 asks to tell the author about. */
    private static final List<Class<?>> MUST_BE_SUBSCRIBED = List.of(
            AccountRegistered.class,
            PasswordResetRequested.class,
            AccountBlocked.class,
            AccountDeletionRequested.class,
            AccountDeleted.class,
            CoachingRelationRequested.class,
            CoachingRelationEstablished.class,
            CoachingRelationDeclined.class,
            CoachingRelationEnded.class,
            CoachingRelationSuspended.class,
            PlanAssignedToClient.class,
            MessageSent.class,
            WorkoutCommented.class,
            VideoCommented.class,
            MediaExpiringSoon.class,
            ClientInactive.class,
            ExerciseSubmissionReviewed.class);

    @Test
    @DisplayName("Every event docs/21 §21.7 lists has a listener in this module")
    void everyDocumentedEventIsSubscribedTo() {
        Set<Class<?>> subscribed = subscribedEventTypes();

        assertThat(subscribed).containsAll(MUST_BE_SUBSCRIBED);
    }

    /**
     * And nothing else. A new listener here means a new email somebody receives, which is a product
     * decision rather than a refactor — so it fails until this list says so.
     */
    @Test
    void nothingElseIsSubscribedTo() {
        assertThat(subscribedEventTypes()).containsExactlyInAnyOrderElementsOf(MUST_BE_SUBSCRIBED);
    }

    private static Set<Class<?>> subscribedEventTypes() {
        ClassPathScanningCandidateComponentProvider scanner =
                new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AssignableTypeFilter(Object.class));

        return scanner.findCandidateComponents("com.fitness.notification.internal.listener").stream()
                .map(BeanDefinition::getBeanClassName)
                .map(EventSubscriptionCoverageTest::load)
                .filter(type -> type.getAnnotation(Component.class) != null)
                .flatMap(type -> Arrays.stream(type.getDeclaredMethods()))
                .filter(method -> method.getAnnotation(ApplicationModuleListener.class) != null)
                .map(EventSubscriptionCoverageTest::eventTypeOf)
                .collect(Collectors.toSet());
    }

    private static Class<?> eventTypeOf(Method method) {
        assertThat(method.getParameterCount())
                .as("%s takes exactly one event", method)
                .isEqualTo(1);
        return method.getParameterTypes()[0];
    }

    private static Class<?> load(String className) {
        try {
            return Class.forName(className);
        } catch (ClassNotFoundException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
