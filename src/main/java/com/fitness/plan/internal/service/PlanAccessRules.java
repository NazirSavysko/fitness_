package com.fitness.plan.internal.service;

import com.fitness.auth.api.ApplicationRole;
import com.fitness.auth.api.CurrentUser;
import com.fitness.auth.api.CurrentUserProvider;
import com.fitness.plan.internal.domain.PlanKind;
import com.fitness.plan.internal.domain.TrainingPlan;
import com.fitness.plan.spi.CoachingPort;
import com.fitness.plan.spi.WorkoutStatusPort;
import com.fitness.shared.error.ConflictException;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.ForbiddenException;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * docs/05 §5.2. Permission checks live in the module that owns the data, never in a controller and
 * never in a client.
 *
 * <table>
 *   <caption>Who may edit a programme</caption>
 *   <tr><td>the user has no active trainer</td><td>the user, their own programmes</td></tr>
 *   <tr><td>the user has an active trainer</td><td>only that trainer</td></tr>
 *   <tr><td>a trainer's own template</td><td>that trainer</td></tr>
 *   <tr><td>anybody else</td><td>nobody</td></tr>
 * </table>
 */
@Component
@RequiredArgsConstructor
public class PlanAccessRules {

    private final CurrentUserProvider currentUsers;
    private final CoachingPort coaching;
    private final WorkoutStatusPort workouts;

    public CurrentUser requireVerifiedUser() {
        CurrentUser user = currentUsers.requireCurrentUser();
        if (!user.emailVerified()) {
            throw new ForbiddenException(ErrorCode.EMAIL_NOT_VERIFIED, "A verified email address is required");
        }
        return user;
    }

    public CurrentUser requireTrainer() {
        CurrentUser user = requireVerifiedUser();
        if (!user.hasRole(ApplicationRole.TRAINER)) {
            throw new ForbiddenException(ErrorCode.TRAINER_ROLE_REQUIRED, "The trainer role is required");
        }
        return user;
    }

    public void requireReadable(TrainingPlan plan, CurrentUser user) {
        if (canRead(plan, user.userId())) {
            return;
        }
        throw new ForbiddenException(ErrorCode.ACCESS_DENIED, "This programme is not yours to read");
    }

    public void requireEditable(TrainingPlan plan, CurrentUser user) {
        requireManageable(plan, user);
        if (plan.getStatus().readOnly()) {
            throw new ConflictException(ErrorCode.PLAN_ARCHIVED, "An archived programme is read only");
        }
    }

    /**
     * The ownership half of {@link #requireEditable} without the read-only guard, for the one
     * operation that has to reach an archived programme: bringing it back out of the archive.
     */
    public void requireManageable(TrainingPlan plan, CurrentUser user) {
        switch (plan.getKind()) {
            case TEMPLATE -> {
                if (!plan.getAuthorUserId().equals(user.userId())) {
                    throw notEditable("Only the trainer who wrote a template may change it");
                }
            }
            case PERSONAL -> requirePersonalPlanEditable(plan, user);
        }
    }

    /**
     * docs/05 §5.3: a copy is made of your own programme or of your own template. A trainer who
     * wants a client's programme for later saves it as a template instead.
     */
    public void requireCopyable(TrainingPlan plan, CurrentUser user) {
        boolean own = plan.getOwnerUserId().equals(user.userId())
                || (plan.getKind() == PlanKind.TEMPLATE && plan.getAuthorUserId().equals(user.userId()));
        if (!own) {
            throw new ForbiddenException(
                    ErrorCode.PLAN_NOT_EDITABLE, "Only your own programmes and templates can be copied");
        }
    }

    /** docs/05 §5.9: a day whose workout has already started cannot move under the person doing it. */
    public void requireDayNotInProgress(UUID planDayId) {
        if (workouts.isDayInProgress(planDayId)) {
            throw new ConflictException(
                    ErrorCode.PLAN_DAY_IN_PROGRESS,
                    "A training day with a workout in progress cannot be edited");
        }
    }

    /** docs/14 §14.3: a programme with a recorded workout may be archived but never deleted. */
    public void requireDeletable(TrainingPlan plan) {
        if (workouts.hasAnyWorkout(plan.getId())) {
            throw new ConflictException(
                    ErrorCode.PLAN_HAS_WORKOUTS,
                    "A programme with recorded workouts can only be archived");
        }
    }

    public boolean canRead(TrainingPlan plan, UUID userId) {
        if (plan.getOwnerUserId().equals(userId)) {
            return true;
        }
        if (plan.getKind() == PlanKind.TEMPLATE) {
            return plan.getAuthorUserId().equals(userId);
        }
        return coaching.isActiveTrainerOf(userId, plan.getOwnerUserId());
    }

    private void requirePersonalPlanEditable(TrainingPlan plan, CurrentUser user) {
        if (plan.getOwnerUserId().equals(user.userId())) {
            if (coaching.hasActiveTrainer(user.userId())) {
                throw notEditable("Your trainer manages your programmes while your cooperation is active");
            }
            return;
        }
        if (!coaching.isActiveTrainerOf(user.userId(), plan.getOwnerUserId())) {
            throw notEditable("Only the active trainer of this person may change their programmes");
        }
    }

    private static ForbiddenException notEditable(String detail) {
        return new ForbiddenException(ErrorCode.PLAN_NOT_EDITABLE, detail);
    }
}
