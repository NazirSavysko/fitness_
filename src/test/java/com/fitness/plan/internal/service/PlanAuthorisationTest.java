package com.fitness.plan.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fitness.auth.api.ApplicationRole;
import com.fitness.auth.api.CurrentUser;
import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.plan.internal.domain.PlanDetails;
import com.fitness.plan.internal.domain.PlanKind;
import com.fitness.plan.internal.domain.PlanStatus;
import com.fitness.plan.internal.domain.TrainingPlan;
import com.fitness.plan.spi.CoachingPort;
import com.fitness.plan.spi.WorkoutStatusPort;
import com.fitness.shared.error.ApiException;
import com.fitness.shared.error.ErrorCode;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** docs/05 §5.2 and §5.9, docs/14 §14.3. Permission lives in the module that owns the data. */
class PlanAuthorisationTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
    private static final UUID OWNER = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID TRAINER = UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");
    private static final UUID STRANGER = UUID.fromString("dddddddd-dddd-4ddd-8ddd-dddddddddddd");

    private final CurrentUserProvider currentUsers = mock(CurrentUserProvider.class);
    private final CoachingPort coaching = mock(CoachingPort.class);
    private final WorkoutStatusPort workouts = mock(WorkoutStatusPort.class);

    private PlanAccessRules access;

    @BeforeEach
    void setUp() {
        access = new PlanAccessRules(currentUsers, coaching, workouts);
        when(coaching.hasActiveTrainer(any())).thenReturn(false);
        when(coaching.isActiveTrainerOf(any(), any())).thenReturn(false);
        when(workouts.isDayInProgress(any())).thenReturn(false);
        when(workouts.hasAnyWorkout(any())).thenReturn(false);
    }

    @Test
    void aUserWithoutATrainerEditsTheirOwnProgramme() {
        assertThatCode(() -> access.requireEditable(plan(OWNER, OWNER, PlanKind.PERSONAL), user(OWNER)))
                .doesNotThrowAnyException();
    }

    @Test
    void aUserWithAnActiveTrainerCannotEditTheirOwnProgramme() {
        when(coaching.hasActiveTrainer(OWNER)).thenReturn(true);

        assertThatThrownBy(() -> access.requireEditable(plan(OWNER, OWNER, PlanKind.PERSONAL), user(OWNER)))
                .isInstanceOfSatisfying(ApiException.class,
                        exception -> assertThat(exception.code()).isEqualTo(ErrorCode.PLAN_NOT_EDITABLE));
    }

    @Test
    void aTrainerCannotEditAProgrammeOfSomebodyWhoIsNotTheirActiveClient() {
        TrainingPlan plan = plan(OWNER, OWNER, PlanKind.PERSONAL);

        assertThatThrownBy(() -> access.requireEditable(plan, user(TRAINER, ApplicationRole.TRAINER)))
                .isInstanceOfSatisfying(ApiException.class,
                        exception -> assertThat(exception.code()).isEqualTo(ErrorCode.PLAN_NOT_EDITABLE));

        when(coaching.isActiveTrainerOf(TRAINER, OWNER)).thenReturn(true);
        assertThatCode(() -> access.requireEditable(plan, user(TRAINER, ApplicationRole.TRAINER)))
                .doesNotThrowAnyException();
    }

    @Test
    void aTemplateBelongsToTheTrainerWhoWroteIt() {
        TrainingPlan template = plan(TRAINER, TRAINER, PlanKind.TEMPLATE);

        assertThatCode(() -> access.requireEditable(template, user(TRAINER, ApplicationRole.TRAINER)))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> access.requireEditable(template, user(STRANGER)))
                .isInstanceOfSatisfying(ApiException.class,
                        exception -> assertThat(exception.code()).isEqualTo(ErrorCode.PLAN_NOT_EDITABLE));
    }

    @Test
    void aDayWithAWorkoutInProgressCannotBeEdited() {
        UUID dayId = UUID.randomUUID();
        when(workouts.isDayInProgress(dayId)).thenReturn(true);

        assertThatThrownBy(() -> access.requireDayNotInProgress(dayId))
                .isInstanceOfSatisfying(ApiException.class,
                        exception -> assertThat(exception.code()).isEqualTo(ErrorCode.PLAN_DAY_IN_PROGRESS));
    }

    @Test
    void aProgrammeWithRecordedWorkoutsCannotBeDeletedButCanBeArchived() {
        TrainingPlan plan = plan(OWNER, OWNER, PlanKind.PERSONAL);
        when(workouts.hasAnyWorkout(plan.getId())).thenReturn(true);

        assertThatThrownBy(() -> access.requireDeletable(plan))
                .isInstanceOfSatisfying(ApiException.class,
                        exception -> assertThat(exception.code()).isEqualTo(ErrorCode.PLAN_HAS_WORKOUTS));

        plan.archive(NOW);
        assertThat(plan.getStatus()).isEqualTo(PlanStatus.ARCHIVED);
    }

    @Test
    void anArchivedProgrammeIsReadOnly() {
        TrainingPlan plan = plan(OWNER, OWNER, PlanKind.PERSONAL);
        plan.archive(NOW);

        assertThatThrownBy(() -> access.requireEditable(plan, user(OWNER)))
                .isInstanceOfSatisfying(ApiException.class,
                        exception -> assertThat(exception.code()).isEqualTo(ErrorCode.PLAN_ARCHIVED));
    }

    @Test
    void anArchivedProgrammeCanStillBeBroughtBackByWhoeverManagesIt() {
        TrainingPlan plan = plan(OWNER, OWNER, PlanKind.PERSONAL);
        plan.archive(NOW);

        assertThatThrownBy(() -> access.requireManageable(plan, user(STRANGER)))
                .isInstanceOfSatisfying(ApiException.class,
                        exception -> assertThat(exception.code()).isEqualTo(ErrorCode.PLAN_NOT_EDITABLE));
        assertThatCode(() -> access.requireManageable(plan, user(OWNER))).doesNotThrowAnyException();
    }

    @Test
    void onlyYourOwnProgrammesAndTemplatesCanBeCopied() {
        when(coaching.isActiveTrainerOf(TRAINER, OWNER)).thenReturn(true);
        TrainingPlan clientProgramme = plan(OWNER, OWNER, PlanKind.PERSONAL);

        assertThatCode(() -> access.requireCopyable(clientProgramme, user(OWNER)))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> access.requireCopyable(
                clientProgramme, user(TRAINER, ApplicationRole.TRAINER)))
                .isInstanceOfSatisfying(ApiException.class,
                        exception -> assertThat(exception.code()).isEqualTo(ErrorCode.PLAN_NOT_EDITABLE));
        assertThatCode(() -> access.requireCopyable(
                plan(TRAINER, TRAINER, PlanKind.TEMPLATE), user(TRAINER, ApplicationRole.TRAINER)))
                .doesNotThrowAnyException();
    }

    @Test
    void anActiveTrainerReadsTheProgrammeTheyManage() {
        TrainingPlan plan = plan(OWNER, OWNER, PlanKind.PERSONAL);
        assertThat(access.canRead(plan, STRANGER)).isFalse();

        when(coaching.isActiveTrainerOf(TRAINER, OWNER)).thenReturn(true);
        assertThat(access.canRead(plan, TRAINER)).isTrue();
        assertThat(access.canRead(plan, OWNER)).isTrue();
    }

    @Test
    void anUnverifiedEmailBlocksEverything() {
        when(currentUsers.requireCurrentUser())
                .thenReturn(new CurrentUser(OWNER, "owner@example.test", false, Set.of(ApplicationRole.USER)));

        assertThatThrownBy(() -> access.requireVerifiedUser())
                .isInstanceOfSatisfying(ApiException.class,
                        exception -> assertThat(exception.code()).isEqualTo(ErrorCode.EMAIL_NOT_VERIFIED));
    }

    @Test
    void theTrainerRoleIsRequiredForTemplateWork() {
        user(OWNER);

        assertThatThrownBy(() -> access.requireTrainer())
                .isInstanceOfSatisfying(ApiException.class,
                        exception -> assertThat(exception.code()).isEqualTo(ErrorCode.TRAINER_ROLE_REQUIRED));
    }

    @Test
    void temporaryPortsLeaveEverybodyInChargeOfTheirOwnProgrammes() {
        CoachingPort temporaryCoaching = new com.fitness.plan.spi.temporary.TemporaryCoachingAdapter();
        WorkoutStatusPort temporaryWorkouts =
                new com.fitness.plan.spi.temporary.TemporaryWorkoutStatusAdapter();

        assertThat(temporaryCoaching.hasActiveTrainer(OWNER)).isFalse();
        assertThat(temporaryCoaching.isActiveTrainerOf(TRAINER, OWNER)).isFalse();
        assertThat(temporaryWorkouts.isDayInProgress(UUID.randomUUID())).isFalse();
        assertThat(temporaryWorkouts.hasAnyWorkout(UUID.randomUUID())).isFalse();
    }

    private static TrainingPlan plan(UUID ownerUserId, UUID authorUserId, PlanKind kind) {
        return TrainingPlan.create(
                UUID.randomUUID(), ownerUserId, authorUserId, kind,
                new PlanDetails("Programme", null, null, null, null), NOW);
    }

    private CurrentUser user(UUID userId, ApplicationRole... roles) {
        Set<ApplicationRole> granted = roles.length == 0
                ? Set.of(ApplicationRole.USER)
                : Set.of(roles);
        CurrentUser user = new CurrentUser(userId, userId + "@example.test", true, granted);
        when(currentUsers.currentUser()).thenReturn(Optional.of(user));
        when(currentUsers.requireCurrentUser()).thenReturn(user);
        return user;
    }
}
