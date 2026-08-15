package com.fitness.plan.internal.service;

import com.fitness.plan.api.PlanDaySnapshot;
import com.fitness.plan.api.PlanDaySummary;
import com.fitness.plan.api.PlanFacade;
import com.fitness.plan.internal.domain.PlanDay;
import com.fitness.plan.internal.domain.TrainingPlan;
import com.fitness.plan.internal.mapper.PlanTreeMapper;
import com.fitness.plan.internal.repository.PlanStore;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The published side of the module.
 *
 * <p>{@link #getDaySnapshot} returns a fully materialised tree of plain records with simple mode
 * already expanded, so a caller can copy it into a session without ever touching an entity or a
 * lazy reference.
 */
@Service
@RequiredArgsConstructor
public class JpaPlanFacade implements PlanFacade {

    private final PlanStore store;
    private final PlanCatalogue catalogue;
    private final PlanAccessRules access;

    @Override
    @Transactional(readOnly = true)
    public Optional<UUID> findActivePlanId(UUID userId) {
        return store.findActivePlanId(userId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PlanDaySummary> listDaysOfActivePlan(UUID userId) {
        return store.findActivePlanId(userId)
                .flatMap(store::loadTree)
                .map(plan -> {
                    List<PlanDaySummary> summaries = new ArrayList<>(plan.days().size());
                    plan.days().forEach(day -> summaries.add(PlanTreeMapper.toDaySummary(day)));
                    return List.copyOf(summaries);
                })
                .orElseGet(List::of);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PlanDaySnapshot> getDaySnapshot(UUID planDayId, UUID userId) {
        return store.findPlanIdOfDay(planDayId)
                .flatMap(store::loadTree)
                .filter(plan -> access.canRead(plan, userId))
                .flatMap(plan -> snapshot(plan, planDayId));
    }

    private Optional<PlanDaySnapshot> snapshot(TrainingPlan plan, UUID planDayId) {
        Optional<PlanDay> day = plan.day(planDayId);
        return day.map(found -> PlanTreeMapper.toSnapshot(
                found, catalogue.summaries(PlanTreeMapper.exerciseIds(found))));
    }
}
