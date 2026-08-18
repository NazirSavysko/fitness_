package com.fitness.plan.internal.service;

import com.fitness.auth.api.CurrentUser;
import com.fitness.plan.api.event.PlanAssignedToClient;
import com.fitness.plan.internal.domain.PlanKind;
import com.fitness.plan.internal.domain.TrainingPlan;
import com.fitness.plan.internal.mapper.PlanTreeMapper;
import com.fitness.plan.internal.repository.PlanStore;
import com.fitness.plan.spi.CoachingPort;
import com.fitness.shared.error.ErrorCode;
import com.fitness.shared.error.ForbiddenException;
import com.fitness.shared.error.NotFoundException;
import java.time.Clock;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Templates.
 *
 * <p>Applying one creates a fully independent copy, never a link. A link would mean that a trainer
 * tidying up a template silently rewrote the programme of every client it had ever been applied to
 * — data loss that surfaces weeks later (docs/05 §5.3).
 */
@Service
@RequiredArgsConstructor
public class PlanTemplateService {

    private final PlanStore store;
    private final PlanLookup lookup;
    private final PlanAccessRules access;
    private final CoachingPort coaching;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    @Transactional(readOnly = true)
    public Page<PlanSummaryView> list(Pageable pageable) {
        CurrentUser trainer = access.requireTrainer();
        return store.listTemplates(trainer.userId(), pageable).map(PlanTreeMapper::toSummary);
    }

    @Transactional
    public PlanSummaryView saveAsTemplate(UUID planId, String name) {
        CurrentUser trainer = access.requireTrainer();
        TrainingPlan source = lookup.requireTree(planId);
        access.requireReadable(source, trainer);
        TrainingPlan template = PlanErrors.get(() -> source.copyFor(
                UUID.randomUUID(),
                trainer.userId(),
                trainer.userId(),
                PlanKind.TEMPLATE,
                source.details().renamedTo(name),
                UUID::randomUUID,
                clock.instant()));
        return PlanTreeMapper.toSummary(store.save(template));
    }

    /** The client becomes the owner and the trainer stays the author (docs/05 §5.3). */
    @Transactional
    public PlanSummaryView apply(UUID templateId, UUID clientId, @Nullable String name) {
        CurrentUser trainer = access.requireTrainer();
        TrainingPlan template = lookup.requireTree(templateId);
        if (template.getKind() != PlanKind.TEMPLATE
                || !template.getAuthorUserId().equals(trainer.userId())) {
            throw new NotFoundException(ErrorCode.PLAN_TEMPLATE_NOT_FOUND, "The template was not found");
        }
        if (!coaching.isActiveTrainerOf(trainer.userId(), clientId)) {
            throw new ForbiddenException(
                    ErrorCode.PLAN_NOT_EDITABLE,
                    "A template can only be applied to a client you are actively coaching");
        }
        TrainingPlan applied = PlanErrors.get(() -> template.copyFor(
                UUID.randomUUID(),
                clientId,
                trainer.userId(),
                PlanKind.PERSONAL,
                name == null ? template.details() : template.details().renamedTo(name),
                UUID::randomUUID,
                clock.instant()));
        TrainingPlan saved = store.save(applied);
        events.publishEvent(new PlanAssignedToClient(
                UUID.randomUUID(), saved.getId(), saved.details().name(),
                clientId, trainer.userId(), clock.instant()));
        return PlanTreeMapper.toSummary(saved);
    }
}
