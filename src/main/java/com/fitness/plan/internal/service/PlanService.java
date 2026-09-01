package com.fitness.plan.internal.service;

import com.fitness.auth.api.CurrentUser;
import com.fitness.plan.internal.domain.PlanDay;
import com.fitness.plan.internal.domain.PlanDetails;
import com.fitness.plan.internal.domain.PlanKind;
import com.fitness.plan.internal.domain.TrainingPlan;
import com.fitness.plan.internal.mapper.PlanTreeMapper;
import com.fitness.plan.internal.repository.PlanStore;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Programme level operations: create, read, rename, activate, archive, copy and delete. */
@Service
@RequiredArgsConstructor
public class PlanService {

    private final PlanStore store;
    private final PlanLookup lookup;
    private final PlanCatalogue catalogue;
    private final PlanAccessRules access;
    private final Clock clock;

    @Transactional
    public PlanSummaryView create(PlanDetails details) {
        CurrentUser user = access.requireVerifiedUser();
        TrainingPlan plan = PlanErrors.get(() -> TrainingPlan.create(
                UUID.randomUUID(), user.userId(), user.userId(), PlanKind.PERSONAL, details, clock.instant()));
        return PlanTreeMapper.toSummary(store.save(plan));
    }

    @Transactional(readOnly = true)
    public Page<PlanSummaryView> list(Pageable pageable) {
        CurrentUser user = access.requireVerifiedUser();
        return store.listOwned(user.userId(), PlanKind.PERSONAL, pageable).map(PlanTreeMapper::toSummary);
    }

    /**
     * The whole programme in one response. The tree is materialised by a fixed number of queries,
     * one per level, so a builder screen never fans out into hundreds of them.
     */
    @Transactional(readOnly = true)
    public PlanTreeView tree(UUID planId) {
        CurrentUser user = access.requireVerifiedUser();
        TrainingPlan plan = lookup.requireTree(planId);
        access.requireReadable(plan, user);
        return PlanTreeMapper.toTree(plan, catalogue.summaries(PlanTreeMapper.exerciseIds(plan)));
    }

    /**
     * The programme this person is on right now, for the trainer's client card (docs/09 §9.4).
     *
     * <p>Goes through the same {@link #tree} as every other reader, so the plan module's own access
     * rule applies unchanged: a trainer reads their active client's programme, and nobody else's.
     */
    @Transactional(readOnly = true)
    public PlanTreeView activePlanOf(UUID clientId) {
        UUID planId = store.findActivePlanId(clientId).orElseThrow(PlanErrors::planNotFound);
        return tree(planId);
    }

    @Transactional
    public PlanSummaryView update(UUID planId, PlanDetails details) {
        TrainingPlan plan = editablePlan(planId);
        PlanErrors.run(() -> plan.revise(details, clock.instant()));
        return PlanTreeMapper.toSummary(plan);
    }

    /**
     * docs/05 §5.3: only one programme is active at a time. The previous one is written back before
     * the new one becomes active, because the constraint enforcing the rule is checked per
     * statement rather than at commit.
     */
    @Transactional
    public PlanSummaryView activate(UUID planId) {
        TrainingPlan plan = editablePlan(planId);
        Optional<TrainingPlan> previouslyActive = store.findActive(plan.getOwnerUserId());
        previouslyActive
                .filter(active -> !active.getId().equals(planId))
                .ifPresent(active -> {
                    PlanErrors.run(() -> active.deactivate(clock.instant()));
                    store.flush();
                });
        PlanErrors.run(() -> plan.activate(clock.instant()));
        return PlanTreeMapper.toSummary(plan);
    }

    @Transactional
    public PlanSummaryView archive(UUID planId) {
        CurrentUser user = access.requireVerifiedUser();
        TrainingPlan plan = lookup.requireTree(planId);
        access.requireEditable(plan, user);
        PlanErrors.run(() -> plan.archive(clock.instant()));
        return PlanTreeMapper.toSummary(plan);
    }

    @Transactional
    public PlanSummaryView restore(UUID planId) {
        CurrentUser user = access.requireVerifiedUser();
        TrainingPlan plan = lookup.requireTree(planId);
        // An archived plan is read only, so restoring it cannot go through the editable check.
        access.requireManageable(plan, user);
        PlanErrors.run(() -> plan.restore(clock.instant()));
        return PlanTreeMapper.toSummary(plan);
    }

    /** A copy is independent down to the last step and always starts as a draft. */
    @Transactional
    public PlanSummaryView copy(UUID planId, String name) {
        CurrentUser user = access.requireVerifiedUser();
        TrainingPlan source = lookup.requireTree(planId);
        access.requireCopyable(source, user);
        TrainingPlan copy = PlanErrors.get(() -> source.copyFor(
                UUID.randomUUID(),
                user.userId(),
                user.userId(),
                source.getKind(),
                source.details().renamedTo(name),
                UUID::randomUUID,
                clock.instant()));
        return PlanTreeMapper.toSummary(store.save(copy));
    }

    @Transactional
    public void delete(UUID planId) {
        CurrentUser user = access.requireVerifiedUser();
        TrainingPlan plan = lookup.requireTree(planId);
        access.requireEditable(plan, user);
        access.requireDeletable(plan);
        store.delete(plan);
    }

    @Transactional
    public PlanDayView addDay(UUID planId, DayCommand command) {
        TrainingPlan plan = editablePlan(planId);
        PlanDay day = PlanErrors.get(() -> plan.addDay(
                UUID.randomUUID(), command.name(), command.note(), clock.instant()));
        return PlanTreeMapper.toDay(day, catalogue.summaries(PlanTreeMapper.exerciseIds(day)));
    }

    @Transactional
    public PlanTreeView reorderDays(UUID planId, List<UUID> orderedDayIds) {
        TrainingPlan plan = editablePlan(planId);
        if (!PlanErrors.get(() -> plan.reorderDays(orderedDayIds, clock.instant()))) {
            throw PlanErrors.orderMismatch();
        }
        return PlanTreeMapper.toTree(plan, catalogue.summaries(PlanTreeMapper.exerciseIds(plan)));
    }

    private TrainingPlan editablePlan(UUID planId) {
        CurrentUser user = access.requireVerifiedUser();
        TrainingPlan plan = lookup.requireTree(planId);
        access.requireEditable(plan, user);
        return plan;
    }
}
